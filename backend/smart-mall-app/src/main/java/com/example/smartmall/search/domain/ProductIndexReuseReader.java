package com.example.smartmall.search.domain;

import java.util.List;
import java.util.function.Function;
/** No model call: reuse only a current source vector verified against its fresh SQL embedding inputs. */
public interface ProductIndexReuseReader {
    ProductIndexDocument readVerified(ProductSearchIndexContract source,String productId,long requiredVersion,
            Function<List<Double>,ProductIndexDocument> expected);
}
