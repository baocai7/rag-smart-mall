/**
 * @module api/admin-catalog
 * 后台商品与类目管理 API 聚合入口。
 * 当前统一转发自演示数据库层（`@/mocks/admin-catalog-db`），涵盖品牌、类目、后台商品、索引同步及演示重置操作。
 */
export {
  listBrands,
  saveBrand,
  toggleBrand,
  listCategories,
  saveCategory,
  setCategoryEnabled,
  listAdminProducts,
  getAdminProduct,
  createAdminProduct,
  saveAdminProduct,
  transitionProduct,
  listIndexSync,
  rebuildIndex,
  rebuildAllIndex,
  resetAdminCatalogDemo,
} from '@/mocks/admin-catalog-db'
