// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入品牌持久化访问端口。
import com.example.smartmall.catalog.domain.BrandRepository;
// 引入启用类目的 ID、父节点与排序定义。
import com.example.smartmall.catalog.domain.CategoryDefinition;
// 引入类目持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入属性持久化访问端口。
import com.example.smartmall.catalog.domain.ProductIndexAttributeRepository;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductProjectionStateRepository;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入集合复制、包装与占位符辅助。
import java.util.Collections;
// 引入无序去重集合。
import java.util.HashSet;
// 引入键值映射。
import java.util.Map;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入索引收集时保留原始对象。
import java.util.function.Function;
// 引入将类目列表收集为按 ID 查询的映射。
import java.util.stream.Collectors;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入事务隔离级别。
import org.springframework.transaction.annotation.Isolation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

/** Short consistent catalog read; callers invoke Embedding only after this transaction ends. */
// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 以短只读事务读取商品投影、目录层级和启用 SKU，生成搜索索引所需的完整商品视图；Embedding 由事务外的调用方完成。
public class CatalogProductIndexQueryService {
    // 商品数量或商品读取端口。
    private final ProductAdministrationRepository products;
    // 类目集合。
    private final CategoryRepository categories;
    // 品牌集合。
    private final BrandRepository brands;
    // 属性集合。
    private final ProductIndexAttributeRepository attributes;
    // 商品投影状态读取端口。
    private final ProductProjectionStateRepository states;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CatalogProductIndexQueryService(ProductAdministrationRepository products, CategoryRepository categories,
            // 品牌集合。
            BrandRepository brands, ProductIndexAttributeRepository attributes, ProductProjectionStateRepository states) {
        // 保存注入的商品数量或商品读取端口。
        this.products = products;
        // 保存注入的类目集合。
        this.categories = categories;
        // 保存注入的品牌集合。
        this.brands = brands;
        // 保存注入的属性集合。
        this.attributes = attributes;
        // 保存注入的商品投影状态读取端口。
        this.states = states;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true)
    // 按商品 ID 游标分批扫描，限制单次扫描规模。
    public java.util.List<Long> scanProductIds(long afterId,int limit){
        // 限制游标非负及批次大小合法；重建最多读 21 个 ID，发布校验最多读 20 个。
        if(afterId<0 || limit<1 || limit>21)throw new IllegalArgumentException("Invalid catalog rebuild page.");
        // 返回按商品 ID 游标读取下一批商品投影。
        return java.util.List.copyOf(states.scanAfter(afterId,limit));
    }
    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true)
    // 读取指定商品当前的投影版本。
    public Optional<Long> projectionVersion(long productId){
        // 商品 ID 必须是正数，拒绝非法投影或索引查询。
        if(productId<=0)throw new IllegalArgumentException("Invalid projection identity.");
        // 读取指定商品当前的投影版本。
        return states.find(productId).map(ProductProjectionStateRepository.State::version);
    }

    /** Current version/eligibility requirements in one bounded consistent catalog read. */
    // 使用只读事务，同一事务内保持可重复读取，超时 5 秒，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,timeout=5)
    // 在一次有界的一致性读取中取得商品版本和是否可索引，用于发布校验。
    public java.util.List<PublicationRequirement> publicationRequirements(long afterId,int limit){
        // 限制游标非负及批次大小合法；重建最多读 21 个 ID，发布校验最多读 20 个。
        if(afterId<0||limit<1||limit>20)throw new IllegalArgumentException("Invalid publication catalog page.");
        // 返回按商品 ID 游标读取下一批商品投影。
        return states.scanAfter(afterId,limit).stream().map(id->{
            // 设置待处理的值：在一致性只读事务中绑定商品版本与索引视图，已下架或删除的版本保留为空视图。
            var value=snapshot(id).orElseThrow(()->new IllegalStateException("Catalog row disappeared during publication read."));
            // 返回商品 ID、当前版本与是否可索引的发布要求。
            return new PublicationRequirement(id,value.version(),value.product().isPresent());
        }).toList();
    }
    // 定义商品 ID、当前版本与是否可索引的发布要求。
    public record PublicationRequirement(long productId,long version,boolean indexable) { }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true)
    // 统计商品总量与可能可检索的上架商品量。
    public ProjectionCounts projectionCounts(){var counts=states.counts();return new ProjectionCounts(counts.products(),counts.onSaleProducts());}
    // 定义商品总量与可能可检索商品量。
    public record ProjectionCounts(long products,long potentiallySearchableProducts) { }

    // 使用只读事务，同一事务内保持可重复读取，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    // 在一致性只读事务中绑定商品版本与索引视图，已下架或删除的版本保留为空视图。
    public Optional<CatalogProductProjectionSnapshot> snapshot(long productId) {
        // 商品 ID 必须是正数，拒绝非法投影或索引查询。
        if (productId <= 0) { throw new IllegalArgumentException("productId must be positive."); }
        // 在一致性只读事务中绑定商品版本与索引视图，已下架或删除的版本保留为空视图。
        return states.find(productId).map(state -> new CatalogProductProjectionSnapshot(state.id(), state.version(),
                "ON_SALE".equals(state.status()) && !state.deleted() ? findIndexable(productId) : Optional.empty()));
    }

    // 使用只读事务，同一事务内保持可重复读取，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    // 只组装当前上架、祖先类目均启用且有启用 SKU 的商品索引视图。
    public Optional<CatalogProductIndexView> findIndexable(long productId) {
        // 商品 ID 必须是正数，拒绝非法投影或索引查询。
        if (productId <= 0) {
            // 抛出错误：商品 ID 必须为正数。
            throw new IllegalArgumentException("productId must be positive.");
        }
        // 设置商品记录：从商品管理或公开仓储重新读取商品完整详情。
        var product = products.findDetail(productId).orElse(null);
        // 商品不存在或当前未上架，不生成公开搜索索引视图。
        if (product == null || !"ON_SALE".equals(product.status())) {
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }
        // 设置是否启用：从数据库读取当前启用的类目定义。
        Map<Long, CategoryDefinition> enabled = categories.findEnabled().stream()
                // 把类目按 ID 收集成映射，供祖先路径回查。
                .collect(Collectors.toMap(CategoryDefinition::id, Function.identity()));
        // 设置类目祖先路径：可按顺序追加的列表。
        var path = new ArrayList<String>();
        // 设置已访问的类目集合或计数：用于去重的集合。
        var visited = new HashSet<Long>();
        // 设置类目 ID：商品记录的类目 ID。
        Long categoryId = product.categoryId();
        // 沿类目父链收集索引需要的类目路径，拒绝缺失或循环节点。
        while (categoryId != null) {
            // 从启用类目索引中读取当前祖先节点；缺失表示类目不可用于公开索引。
            CategoryDefinition category = enabled.get(categoryId);
            // 类目已停用、缺失或祖先链重复，商品当前不可进入搜索索引。
            if (category == null || !visited.add(categoryId)) {
                // 返回未找到可用数据的空 Optional。
                return Optional.empty();
            }
            // 记录当前类目 ID，形成索引使用的祖先路径。
            path.add(Long.toString(categoryId));
            // 设置类目 ID：类目记录或标签的父类目 ID。
            categoryId = category.parentId();
        }
        // 把从叶到根收集的类目路径翻转为从根到叶。
        Collections.reverse(path);
        // 向当前命令、记录或响应传入商品的 SKU 集合、SKU 是否启用。
        var skus = product.skus().stream().filter(sku -> sku.onSale())
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(sku -> new CatalogProductIndexView.Sku(sku.id(), sku.code(), sku.price(), sku.specs(),
                        // 向当前命令、记录或响应传入启用仓库的可用库存提示。
                        sku.stockHint())).toList();
        // 商品没有启用 SKU，不生成公开搜索索引视图。
        if (skus.isEmpty()) {
            // 返回未找到可用数据的空 Optional。
            return Optional.empty();
        }
        // 向当前命令、记录或响应传入品牌 ID。
        var brand = product.brandId() == null ? null : brands.findManagedById(product.brandId())
                // 只保留满足当前业务条件的元素。
                .filter(value -> value.enabled()).orElse(null);
        // 只组装当前上架、祖先类目均启用且有启用 SKU 的商品索引视图。
        return Optional.of(new CatalogProductIndexView(product.id(), product.productNo(), product.title(),
                product.subtitle(), brand == null ? null : brand.id(), brand == null ? "" : brand.name(),
                // 向当前命令、记录或响应传入类目 ID、商品卖点、描述文本。
                product.categoryId(), path, product.sellingPoints(), product.description(),
                // 只取启用属性，并把编码、名称和规范展示值映射为索引属性。
                attributes.findEnabled(productId).stream().map(attribute -> new CatalogProductIndexView.Attribute(
                        // 向当前命令、记录或响应传入业务编码、显示名称、待处理的值。
                        attribute.code(), attribute.name(), attribute.value())).toList(),
                // 向当前命令、记录或响应传入状态、MySQL 中的商品版本、最近更新时间。
                skus, product.status(), product.mysqlVersion(), product.updatedAt()));
    }
}
