// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入函数式映射契约，传递投影构造逻辑。
import java.util.function.Function;
/** No model call: reuse only a current source vector verified against its fresh SQL embedding inputs. */
// 复用向量读取端口，只有源文档版本与新鲜SQL向量输入一致且契约相同时才允许复用。
public interface ProductIndexReuseReader {
    // 读取精确版本的源文档和向量，与当前SQL构造的向量输入比较后才允许复用。
    ProductIndexDocument readVerified(ProductSearchIndexContract source,String productId,long requiredVersion,
            // 声明或传递expected（预期字段值或文档），保持调用参数与当前业务范围一致。
            Function<List<Double>,ProductIndexDocument> expected);
}
