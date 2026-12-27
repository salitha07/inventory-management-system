import api from "./api";

export const getSalesReturns = async (params = {}) => {
  const response = await api.get("/returns", { params });
  return response.data;
};

export const getSalesReturnById = async (returnId) => {
  const response = await api.get(`/returns/${returnId}`);
  return response.data;
};

export const getReturnsBySaleId = async (saleId) => {
  const response = await api.get(`/returns/sale/${saleId}`);
  return response.data;
};

export const createSalesReturn = async (returnData) => {
  const response = await api.post("/returns", returnData);
  return response.data;
};

export default {
  getSalesReturns,
  getSalesReturnById,
  getReturnsBySaleId,
  createSalesReturn,
};
