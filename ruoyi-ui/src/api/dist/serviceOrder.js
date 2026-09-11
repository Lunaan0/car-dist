import request from "@/utils/request";

export function listServiceOrders(params) {
  return request({
    url: "/dist-admin/service-order/list",
    method: "get",
    params,
  });
}
export function getServiceOrder(type, id) {
  return request({
    url: `/dist-admin/service-order/${type}/${id}`,
    method: "get",
  });
}
export function hideServiceOrder(type, id) {
  return request({
    url: `/dist-admin/service-order/${type}/${id}`,
    method: "delete",
  });
}
export function restoreServiceOrder(type, id) {
  return request({
    url: `/dist-admin/service-order/${type}/${id}/restore`,
    method: "put",
  });
}
// 兼容已发布页面的旧导入名；实际语义是后台隐藏，不是物理删除。
export const deleteServiceOrder = hideServiceOrder;
export function advanceAccessoryOrderStatus(id) {
  return request({
    url: `/dist-admin/service-order/accessory/${id}/next-status`,
    method: "put",
  });
}
export function advanceMaintenanceOrderStatus(id) {
  return request({
    url: `/dist-admin/service-order/maintenance/${id}/next-status`,
    method: "put",
  });
}
export function advanceRescueOrderStatus(id) {
  return request({
    url: `/dist-admin/service-order/rescue/${id}/next-status`,
    method: "put",
  });
}
