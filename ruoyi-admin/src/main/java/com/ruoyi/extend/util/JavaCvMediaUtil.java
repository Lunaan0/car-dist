package com.ruoyi.extend.util;

import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.StringUtils;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FrameGrabber;

import java.io.File;
import java.util.concurrent.TimeUnit;

/**
 * 基于 JavaCV 读取本地媒体文件基础信息的工具类。
 *
 * <p>图片尺寸和视频时长均以文件的实际编码信息为准，不依赖文件扩展名。
 * 因此即使上传文件的后缀被重命名，也能由 FFmpeg 在可解码的前提下识别。</p>
 */
public final class JavaCvMediaUtil {

    private JavaCvMediaUtil() {
    }

    /**
     * 读取图片的像素尺寸。
     *
     * <p>返回值中的宽和高均为原始像素数量，例如海报尺寸为 1080 x 1920 时，
     * {@code width} 为 1080，{@code height} 为 1920。展示为“1080*1920”等文本的
     * 格式化工作应由前端完成。</p>
     *
     * @param filePath 图片在服务器本地的绝对或相对路径
     * @return 图片像素尺寸
     */
    public static ImageSize getImageSize(String filePath) {
        File mediaFile = requireReadableFile(filePath);

        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(mediaFile)) {
            grabber.start();
            int width = grabber.getImageWidth();
            int height = grabber.getImageHeight();
            if (width <= 0 || height <= 0) {
                throw new ServiceException("文件不包含可识别的图片像素信息");
            }
            // 部分手机照片和视频会把旋转方向写入媒体元数据，而不会交换编码帧的宽高。
            // 这里返回用户实际看到的显示尺寸，避免竖版素材被错误记录为横版尺寸。
            if (isRightAngleRotation(grabber.getDisplayRotation())) {
                return new ImageSize(height, width);
            }
            return new ImageSize(width, height);
        } catch (FrameGrabber.Exception e) {
            throw new ServiceException("读取图片尺寸失败").setDetailMessage(e.getMessage());
        }
    }

    /**
     * 读取视频总时长，单位为毫秒。
     *
     * <p>FFmpeg 返回的时间单位为微秒。此处统一转换为毫秒，避免调用方混用秒、微秒等单位；
     * 前端可按自己的展示规则将该原始数值格式化为“分:秒”。</p>
     *
     * @param filePath 视频在服务器本地的绝对或相对路径
     * @return 视频总时长，单位为毫秒
     */
    public static long getVideoDurationMillis(String filePath) {
        File mediaFile = requireReadableFile(filePath);

        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(mediaFile)) {
            grabber.start();
            long durationMicros = grabber.getLengthInTime();
            // 普通视频的有效时长应大于零；零通常表示容器未提供或 FFmpeg 未能解析时长信息。
            if (durationMicros <= 0) {
                throw new ServiceException("无法读取视频时长");
            }
            return TimeUnit.MICROSECONDS.toMillis(durationMicros);
        } catch (FrameGrabber.Exception e) {
            throw new ServiceException("读取视频时长失败").setDetailMessage(e.getMessage());
        }
    }

    /**
     * 在加载 FFmpeg 前完成基础校验，使不存在的路径、目录路径等问题得到明确的业务错误，
     * 而不是交由底层本地库产生难以定位的异常信息。
     */
    private static File requireReadableFile(String filePath) {
        if (StringUtils.isBlank(filePath)) {
            throw new ServiceException("媒体文件路径不能为空");
        }

        File mediaFile = new File(filePath);
        if (!mediaFile.isFile() || !mediaFile.canRead()) {
            throw new ServiceException("媒体文件不存在或不可读取");
        }
        return mediaFile;
    }

    /**
     * 判断媒体显示方向是否会使宽高互换。
     *
     * <p>FFmpeg 可能返回负数旋转角度或带小数的角度值，因此先四舍五入并归一化到
     * 0 至 359 度，再识别 90 度和 270 度两种需要交换宽高的情形。</p>
     */
    private static boolean isRightAngleRotation(double displayRotation) {
        int normalizedRotation = Math.floorMod((int) Math.round(displayRotation), 360);
        return normalizedRotation == 90 || normalizedRotation == 270;
    }

    /**
     * 图片的原始像素尺寸。
     *
     * @param width 图片宽度，单位为像素
     * @param height 图片高度，单位为像素
     */
    public record ImageSize(int width, int height) {
    }
}
