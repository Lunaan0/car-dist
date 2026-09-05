import request from '@/utils/request'

/** 通过后端代理调用高德地理编码，避免在浏览器暴露地图服务密钥。 */
export function geocodeAddress(address, city) {
  return request({
    url: '/app/map/gaode/geo',
    method: 'get',
    // 管理端调用的是匿名地图代理，不能把后台 JWT 当成 App token 发送。
    headers: {
      isToken: false
    },
    params: { address, city }
  })
}
