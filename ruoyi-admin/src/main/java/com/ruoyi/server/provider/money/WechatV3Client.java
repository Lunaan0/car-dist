package com.ruoyi.server.provider.money;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.server.config.MoneyGatewayProperties.MerchantProfile;
import com.ruoyi.server.config.MoneyGatewayProperties.Mode;
import com.ruoyi.server.config.MoneyGatewayProperties.Provider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/** 固定官方主机；所有应答先验签，未知结果不可被编排层当作未扣款。 */
@Component
public class WechatV3Client {
    private static final String HOST = "https://api.mch.weixin.qq.com";
    private final MoneyConfigurationRegistry registry;
    private final Transport transport;
    private final Clock clock;
    private final MoneyChannelRequestLimiter limiter;

    @FunctionalInterface
    interface Transport { Reply send(HttpRequest request) throws Exception; }
    record Reply(int status, Map<String, String> headers, String body) { }

    @Autowired
    public WechatV3Client(MoneyConfigurationRegistry registry, MoneyChannelRequestLimiter limiter) {
        this(registry, network(), Clock.systemUTC(), limiter);
    }

    WechatV3Client(MoneyConfigurationRegistry registry, Transport transport, Clock clock) {
        // 隔离签名/协议测试的传输替身；Spring 生产构造器必须注入共享额度。
        this(registry, transport, clock, null);
    }

    WechatV3Client(MoneyConfigurationRegistry registry, Transport transport, Clock clock, MoneyChannelRequestLimiter limiter) {
        this.registry = registry;
        this.transport = transport;
        this.clock = clock;
        this.limiter = limiter;
    }

    private static Transport network() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return request -> {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, String> headers = new java.util.HashMap<>();
            response.headers().map().forEach((key, values) -> {
                if (values.size() == 1) headers.put(key, values.get(0));
            });
            return new Reply(response.statusCode(), headers, response.body());
        };
    }

    public JSONObject request(String profileId, String method, String path, JSONObject data) {
        MerchantProfile profile = profile(profileId);
        try {
            // 路径由适配器构造，拒绝跨主机、片段、控制字符及 GET 请求体。
            if (!path.startsWith("/v3/") || path.contains("#") || path.contains("\n") || path.contains("\r")
                || !("GET".equals(method) || "POST".equals(method)) || ("GET".equals(method) && data != null)) {
                throw new IllegalArgumentException("Invalid Wechat API request");
            }
            URI uri = URI.create(HOST + path);
            if (!"api.mch.weixin.qq.com".equals(uri.getHost())) throw new IllegalArgumentException();
            String body = data == null ? "" : data.toJSONString();
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                .header("Authorization", authorization(profile, method, path, body)).header("Accept", "application/json")
                .header("Content-Type", "application/json").header("Wechatpay-Serial", profile.getPlatformKeyId())
                .method(method, body.isEmpty() ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8)).build();
            if (limiter != null) limiter.acquire(profile);
            Reply reply = transport.send(request);
            verify(profileId, reply.headers(), reply.body());
            JSONObject json = reply.body().isEmpty() ? new JSONObject() : JSON.parseObject(reply.body());
            if (json == null) throw new ChannelUncertainException();
            if (reply.status() >= 200 && reply.status() < 300) return json;
            if (reply.status() >= 500 || reply.status() == 429) throw new ChannelUncertainException();
            String code = json.getString("code");
            if (code == null || !code.matches("[A-Z0-9_]{1,80}")) throw new ChannelUncertainException();
            throw new ChannelRejectedException(code);
        } catch (ChannelRejectedException | ChannelUncertainException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ChannelUncertainException();
        } catch (Exception ex) {
            // 不携带包含请求、账户或密钥路径的原始异常。
            throw new ChannelUncertainException();
        }
    }

    /** 下载微信交易日账单；只有官方主机的原始 UTF-8 文件通过摘要校验后才交给对账层。 */
    public String downloadTradeBill(String profileId, LocalDate date) {
        MerchantProfile profile = profile(profileId);
        if (date == null || !date.isBefore(LocalDate.now(clock.withZone(java.time.ZoneId.of("Asia/Shanghai")))))
            throw new IllegalArgumentException("账单日期必须早于今天");
        JSONObject descriptor = request(profileId, "GET", "/v3/bill/tradebill?bill_date=" + date + "&bill_type=ALL", null);
        try {
            String url = descriptor.getString("download_url");
            URI uri = URI.create(url);
            if (!"https".equals(uri.getScheme())
                || !("api.mch.weixin.qq.com".equals(uri.getHost()) || "api2.mch.weixin.qq.com".equals(uri.getHost()))
                || !"/v3/billdownload/file".equals(uri.getPath()) || uri.getRawQuery() == null
                || uri.getUserInfo() != null || uri.getFragment() != null) throw new ChannelUncertainException();
            String path = uri.getRawPath() + "?" + uri.getRawQuery();
            HttpRequest download = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                .header("Authorization", authorization(profile, "GET", path, ""))
                .header("Accept", "text/plain").GET().build();
            if (limiter != null) limiter.acquire(profile);
            Reply reply = transport.send(download);
            if (reply.status() != 200 || reply.body() == null || reply.body().length() > 20_000_000)
                throw new ChannelUncertainException();
            String algorithm = switch (descriptor.getString("hash_type")) {
                case "SHA1" -> "SHA-1";
                case "SHA256" -> "SHA-256";
                default -> throw new ChannelUncertainException();
            };
            String actual = HexFormat.of().formatHex(MessageDigest.getInstance(algorithm)
                .digest(reply.body().getBytes(StandardCharsets.UTF_8)));
            if (!actual.equalsIgnoreCase(descriptor.getString("hash_value"))) throw new ChannelUncertainException();
            return reply.body();
        } catch (ChannelUncertainException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ChannelUncertainException();
        } catch (Exception ex) {
            throw new ChannelUncertainException();
        }
    }

    private String authorization(MerchantProfile profile, String method, String path, String body) throws Exception {
        String timestamp = Long.toString(clock.instant().getEpochSecond());
        String nonce = nonce();
        String signature = sign(profile, method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + body + "\n");
        return "WECHATPAY2-SHA256-RSA2048 mchid=\"" + profile.getMerchantId()
            + "\",nonce_str=\"" + nonce + "\",timestamp=\"" + timestamp + "\",serial_no=\""
            + profile.getMerchantCertificateSerialNo() + "\",signature=\"" + signature + "\"";
    }

    public void verify(String profileId, Map<String, String> headers, String body) {
        MerchantProfile profile = profile(profileId);
        try {
            String serial = header(headers, "Wechatpay-Serial");
            String timestamp = header(headers, "Wechatpay-Timestamp");
            String nonce = header(headers, "Wechatpay-Nonce");
            String encodedSignature = header(headers, "Wechatpay-Signature");
            long seconds = Long.parseLong(timestamp);
            long now = clock.instant().getEpochSecond();
            if (!profile.getPlatformKeyId().equals(serial) || seconds < now - 300 || seconds > now + 300
                || nonce.isBlank() || body == null) throw new ChannelUncertainException();
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(publicKey(profile));
            verifier.update((timestamp + "\n" + nonce + "\n" + body + "\n").getBytes(StandardCharsets.UTF_8));
            if (!verifier.verify(Base64.getDecoder().decode(encodedSignature))) throw new ChannelUncertainException();
        } catch (Exception ex) { throw new ChannelUncertainException(); }
    }

    /** 必须先验证原始报文，再解析并解密，不能验签重序列化后的 JSON。 */
    public JSONObject decryptNotification(String profileId, Map<String, String> headers, String rawBody) {
        verify(profileId, headers, rawBody);
        try {
            JSONObject resource = JSON.parseObject(rawBody).getJSONObject("resource");
            if (!"AEAD_AES_256_GCM".equals(resource.getString("algorithm"))) throw new ChannelUncertainException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(profile(profileId).getApiV3Key().getBytes(StandardCharsets.UTF_8), "AES"),
                new GCMParameterSpec(128, resource.getString("nonce").getBytes(StandardCharsets.UTF_8)));
            String associated = resource.getString("associated_data");
            if (associated != null) cipher.updateAAD(associated.getBytes(StandardCharsets.UTF_8));
            byte[] plaintext = cipher.doFinal(Base64.getDecoder().decode(resource.getString("ciphertext")));
            JSONObject result = JSON.parseObject(new String(plaintext, StandardCharsets.UTF_8));
            if (result == null) throw new ChannelUncertainException();
            return result;
        } catch (Exception ex) { throw new ChannelUncertainException(); }
    }

    public String encryptName(String profileId, String name) {
        try {
            Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-1AndMGF1Padding");
            cipher.init(Cipher.ENCRYPT_MODE, publicKey(profile(profileId)));
            return Base64.getEncoder().encodeToString(cipher.doFinal(name.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new ChannelUncertainException(); }
    }

    public String sign(String profileId, String message) {
        try { return sign(profile(profileId), message); }
        catch (Exception ex) { throw new ChannelUncertainException(); }
    }

    public String timestamp() { return Long.toString(clock.instant().getEpochSecond()); }
    public String nonce() { return UUID.randomUUID().toString().replace("-", ""); }

    private MerchantProfile profile(String id) {
        MerchantProfile profile = registry.require(id, Provider.WECHAT);
        if (profile.getMode() != Mode.PRODUCTION) throw new ChannelUncertainException();
        return profile;
    }

    private String sign(MerchantProfile profile, String message) throws Exception {
        byte[] der = pem(Files.readString(Path.of(profile.getPrivateKeyPath())));
        PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(message.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signer.sign());
    }

    private PublicKey publicKey(MerchantProfile profile) throws Exception {
        String content = Files.readString(Path.of(profile.getPlatformPublicKeyPath()));
        if (content.contains("BEGIN CERTIFICATE")) {
            return CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(content.getBytes(StandardCharsets.US_ASCII))).getPublicKey();
        }
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(pem(content)));
    }

    private byte[] pem(String value) {
        return Base64.getDecoder().decode(value.replaceAll("-----BEGIN [^-]+-----|-----END [^-]+-----|\\s", ""));
    }

    private String header(Map<String, String> headers, String name) {
        return headers.entrySet().stream().filter(entry -> name.equalsIgnoreCase(entry.getKey()))
            .map(Map.Entry::getValue).findFirst().orElseThrow(ChannelUncertainException::new);
    }
}
