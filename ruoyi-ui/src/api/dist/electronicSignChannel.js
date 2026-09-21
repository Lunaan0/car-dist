import request from '@/utils/request'

export function listElectronicSignChannels(params) { return request({ url: '/dist-electronic-sign-channel/page', method: 'get', params }) }
export function getElectronicSignChannel(id) { return request({ url: `/dist-electronic-sign-channel/${id}`, method: 'get' }) }
export function addElectronicSignChannel(data) { return request({ url: '/dist-electronic-sign-channel', method: 'post', data }) }
export function updateElectronicSignChannel(data) { return request({ url: '/dist-electronic-sign-channel', method: 'put', data }) }
export function copyElectronicSignChannel(id) { return request({ url: `/dist-electronic-sign-channel/${id}/copy`, method: 'post' }) }
export function validateElectronicSignChannel(id) { return request({ url: `/dist-electronic-sign-channel/${id}/validate`, method: 'post' }) }
export function enableElectronicSignChannel(id) { return request({ url: `/dist-electronic-sign-channel/${id}/enable`, method: 'post' }) }
export function stopElectronicSignChannel(id) { return request({ url: `/dist-electronic-sign-channel/${id}/stop`, method: 'post' }) }
export function previewElectronicSignChannel(params) { return request({ url: '/dist-electronic-sign-channel/resolution-preview', method: 'get', params }) }
