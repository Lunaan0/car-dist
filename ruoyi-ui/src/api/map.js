import request from '@/utils/request'

/** 通过后端代理调用高德地理编码，避免在浏览器暴露地图服务密钥。 */
export function geocodeAddress(address, city) {
  return request({
    url: '/app/map/gaode/geo',
    method: 'get',
    params: { address, city }
  })
}
