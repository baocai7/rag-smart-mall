// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入字典缓存读取、回填及失效端口。
import com.example.smartmall.catalog.domain.DictionaryCache;
// 引入字典类型及条目数据。
import com.example.smartmall.catalog.domain.DictionaryDefinition;
// 引入字典持久化访问端口。
import com.example.smartmall.catalog.domain.DictionaryRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 按规范化的字典类型编码先查缓存，未命中时读取启用字典并回填缓存。
public class DictionaryService {

    // 字典类型不存在时统一使用的错误消息。
    private static final String NOT_FOUND_MESSAGE = "Dictionary type was not found.";

    // 目录数据访问端口。
    private final DictionaryRepository repository;
    // 字典缓存端口。
    private final DictionaryCache cache;

    // 注入字典处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public DictionaryService(DictionaryRepository repository, DictionaryCache cache) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的字典缓存端口。
        this.cache = cache;
    }

    // 将字典类型编码去空白并转成大写后，优先读缓存；未命中时查数据库并回填。
    public DictionaryDefinition get(String rawTypeCode) {
        // 把类型编码去空白并转成大写，统一后续缓存键与数据库查询条件。
        String typeCode = normalize(rawTypeCode);
        // 优先返回缓存字典；未命中才从数据库加载，避免每次请求都访问数据库。
        return cache.find(typeCode).orElseGet(() -> loadAndCache(typeCode));
    }

    // 从数据库读取启用字典，未找到则报错，成功后回填缓存。
    private DictionaryDefinition loadAndCache(String typeCode) {
        // 按类型编码读取启用字典，未找到时返回资源不存在错误。
        DictionaryDefinition dictionary = repository.findEnabledByTypeCode(typeCode)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE));
        // 把数据库查到的字典回填缓存，使后续相同类型查询可以直接命中。
        cache.put(dictionary);
        // 返回字典及条目。
        return dictionary;
    }

    // 将字典类型编码去掉两端空白并转为大写，以匹配统一缓存键和数据库编码。
    private String normalize(String typeCode) {
        // 返回去掉两端空白并按固定区域规则统一为大写。
        return typeCode.trim().toUpperCase(Locale.ROOT);
    }
}
