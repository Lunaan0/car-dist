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
export function deleteServiceOrder(type, id) {
  return request({
    url: `/dist-admin/service-order/${type}/${id}`,
    method: "delete",
  });
}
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
