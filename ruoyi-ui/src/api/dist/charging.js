import request from '@/utils/request'

export function listChargingStations(query) {
  return request({
    url: '/dist-admin/charging/station/list',
    method: 'get',
    params: query
  })
}

export function getChargingStation(id) {
  return request({
    url: '/dist-admin/charging/station/' + id,
    method: 'get'
  })
}

export function addChargingStation(data) {
  return request({
    url: '/dist-admin/charging/station',
    method: 'post',
    data: data
  })
}

export function updateChargingStation(data) {
  return request({
    url: '/dist-admin/charging/station',
    method: 'put',
    data: data
  })
}

export function removeChargingStation(ids) {
  return request({
    url: '/dist-admin/charging/station/' + ids,
    method: 'delete'
  })
}

export function listChargingPiles(stationId) {
  return request({
    url: '/dist-admin/charging/station/' + stationId + '/piles',
    method: 'get'
  })
}

export function addChargingPile(data) {
  return request({
    url: '/dist-admin/charging/pile',
    method: 'post',
    data: data
  })
}

export function updateChargingPile(data) {
  return request({
    url: '/dist-admin/charging/pile',
    method: 'put',
    data: data
  })
}

export function removeChargingPile(ids) {
  return request({
    url: '/dist-admin/charging/pile/' + ids,
    method: 'delete'
  })
}

export function getPileRealtime(pileId) {
  return request({
    url: '/dist-admin/charging/pile/' + pileId + '/realtime',
    method: 'get'
  })
}

export function updatePileRealtime(data) {
  return request({
    url: '/dist-admin/charging/pile/realtime',
    method: 'put',
    data: data
  })
}
