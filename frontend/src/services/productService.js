
import api from "./api.js";
import { runDashboardMutation } from "../utils/dashboardRefresh.js";

const PRODUCT_URL = "/products";

// Search products (named export for POS.jsx)
export const searchProducts = async (query, limit = 20) => {
  const response = await api.get(PRODUCT_URL, {
    params: { search: query, size: limit },
  });

  const result = response.data;

  if (!result?.success || !Array.isArray(result.data?.content)) {
    throw new Error(result?.message || "Invalid product response");
  }

  return result.data.content;
};

const productService = {
  // Get all products with search, filters and pagination
  getAllProducts: async (params = {}) => {
    const response = await api.get(PRODUCT_URL, { params });
    return response.data;
  },

  // Get product by ID
  getProductById: async (id) => {
    const response = await api.get(`${PRODUCT_URL}/${id}`);
    return response.data;
  },

  // Search products
  searchProducts,

  // Create a new product
  createProduct: (productData) =>
    runDashboardMutation(async () => {
      const response = await api.post(PRODUCT_URL, productData);
      return response.data;
    }),

  // Update an existing product
  updateProduct: (id, productData) =>
    runDashboardMutation(async () => {
      const response = await api.put(
        `${PRODUCT_URL}/${id}`,
        productData
      );
      return response.data;
    }),

  // Update product active status
  updateProductStatus: (id, active) =>
    runDashboardMutation(async () => {
      const response = await api.patch(
        `${PRODUCT_URL}/${id}/status`,
        { active }
      );
      return response.data;
    }),
};

export default productService;
