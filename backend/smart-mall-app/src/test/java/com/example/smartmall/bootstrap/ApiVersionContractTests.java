// 声明 com.example.smartmall.bootstrap 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.bootstrap;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Method，用于反射访问与代理调用。
import java.lang.reflect.Method;
// 引入 ArrayList，用于集合、空值包装或通用工具。
import java.util.ArrayList;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 AnnotatedElementUtils，用于Spring 框架组件与集成接口。
import org.springframework.core.annotation.AnnotatedElementUtils;
// 引入 Resource，用于Spring 框架组件与集成接口。
import org.springframework.core.io.Resource;
// 引入 CachingMetadataReaderFactory，用于Spring 框架组件与集成接口。
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
// 引入 PathMatchingResourcePatternResolver，用于Spring 框架组件与集成接口。
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
// 引入 RequestMapping，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController，用于Spring 框架组件与集成接口。
import org.springframework.web.bind.annotation.RestController;

/** Build-time guard against REST endpoints escaping the frozen /api/v1 namespace. */
// 验证 ApiVersionContract 的实现、边界和失败处理；下方用例给出具体场景。
class ApiVersionContractTests {

    // 定义 CONTROLLER_PATTERN 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String CONTROLLER_PATTERN =
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "classpath*:com/example/smartmall/**/*.class";
    // 定义 API_PREFIX 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String API_PREFIX = "/api/v1";

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 扫描 REST 控制器，验证所有请求映射使用版本化 API 前缀。
    void everyRestControllerMappingUsesTheVersionedApiPrefix() throws Exception {
        // 创建resolver（PathMatchingResourcePatternResolver），初始化参数见当前表达式。
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        // 创建metadataReaderFactory（CachingMetadataReaderFactory），初始化参数见当前表达式。
        CachingMetadataReaderFactory metadataReaderFactory = new CachingMetadataReaderFactory(resolver);
        // 创建违规列表（List<String>），初始化参数见当前表达式。
        List<String> violations = new ArrayList<>();
        // 计算controllers（int）：0。
        int controllers = 0;

        // 逐个处理 `resolver.getResources(CONTROLLER_PATTERN)` 中的 resource。
        for (Resource resource : resolver.getResources(CONTROLLER_PATTERN)) {
            // 计算metadata（var）：`metadataReaderFactory.getMetadataReader(resource)`。
            var metadata = metadataReaderFactory.getMetadataReader(resource);
            // 计算annotations（var）：`metadata.getAnnotationMetadata()`。
            var annotations = metadata.getAnnotationMetadata();
            // 根据 `!annotations.hasAnnotation(RestController.class.getName()) && !annotations.hasMetaAnnotation(RestController.c…` 决定是否执行此分支。
            if (!annotations.hasAnnotation(RestController.class.getName())
                    // 要求当前附加条件也成立：!annotations.hasMetaAnnotation(RestController.class.getName())) {。
                    && !annotations.hasMetaAnnotation(RestController.class.getName())) {
                // 跳过当前迭代的剩余处理，继续下一项。
                continue;
            }
            // 计算className（String）：`metadata.getClassMetadata().getClassName()`。
            String className = metadata.getClassMetadata().getClassName();
            // 计算controller（Class<?>）：`Class.forName(className, false, getClass().getClassLoader())`。
            Class<?> controller = Class.forName(className, false, getClass().getClassLoader());
            // 根据 `!AnnotatedElementUtils.hasAnnotation(controller, RestController.class)` 决定是否执行此分支。
            if (!AnnotatedElementUtils.hasAnnotation(controller, RestController.class)) {
                // 跳过当前迭代的剩余处理，继续下一项。
                continue;
            }
            // 传入 `controllers++;`，用于当前表达式的数据或参数组合。
            controllers++;
            // 计算classMapping（RequestMapping）：`AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class)`。
            RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
            // 计算classPaths（String[]）：`paths(classMapping)`。
            String[] classPaths = paths(classMapping);
            // 根据 `classPaths.length == 0` 决定是否执行此分支。
            if (classPaths.length == 0) {
                // 向当前集合加入元素：violations.add(controller.getName() + " has no class-level request mapping")。
                violations.add(controller.getName() + " has no class-level request mapping");
                // 跳过当前迭代的剩余处理，继续下一项。
                continue;
            }

            // 计算hasMethodMapping（boolean）：false（条件不成立）。
            boolean hasMethodMapping = false;
            // 逐个处理 `controller.getDeclaredMethods()` 中的 方法。
            for (Method method : controller.getDeclaredMethods()) {
                // 计算methodMapping（RequestMapping）：`AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class)`。
                RequestMapping methodMapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                // 计算methodPaths（String[]）：`paths(methodMapping)`。
                String[] methodPaths = paths(methodMapping);
                // 根据 `methodPaths.length == 0` 决定是否执行此分支。
                if (methodPaths.length == 0) {
                    // 跳过当前迭代的剩余处理，继续下一项。
                    continue;
                }
                // 把 true（条件成立） 保存到hasMethodMapping。
                hasMethodMapping = true;
                // 逐个处理 classPaths 中的 classPath。
                for (String classPath : classPaths) {
                    // 逐个处理 methodPaths 中的 methodPath。
                    for (String methodPath : methodPaths) {
                        // 计算fullPath（String）：`join(classPath, methodPath)`。
                        String fullPath = join(classPath, methodPath);
                        // 根据 `!isVersioned(fullPath)` 决定是否执行此分支。
                        if (!isVersioned(fullPath)) {
                            // 向当前集合加入元素：violations.add(controller.getSimpleName() + "#" + method.getName() + " maps " + fullPath)。
                            violations.add(controller.getSimpleName() + "#" + method.getName() + " maps " + fullPath);
                        }
                    }
                }
            }

            // 根据 `!hasMethodMapping` 决定是否执行此分支。
            if (!hasMethodMapping) {
                // 逐个处理 classPaths 中的 classPath。
                for (String classPath : classPaths) {
                    // 根据 `!isVersioned(classPath)` 决定是否执行此分支。
                    if (!isVersioned(classPath)) {
                        // 向当前集合加入元素：violations.add(controller.getSimpleName() + " maps " + classPath)。
                        violations.add(controller.getSimpleName() + " maps " + classPath);
                    }
                }
            }
        }

        // 开始校验实际结果 controllers).as("REST controllers discovered under the application package").isPositive()，后续链式断言给出期望。
        assertThat(controllers).as("REST controllers discovered under the application package").isPositive();
        // 开始校验实际结果 violations).as("REST endpoint paths must remain under /api/v1").isEmpty()，后续链式断言给出期望。
        assertThat(violations).as("REST endpoint paths must remain under /api/v1").isEmpty();
    }

    // 读取请求映射中声明的路径集合，兼容不同注解属性。
    private String[] paths(RequestMapping mapping) {
        // 根据 mapping未提供 决定是否执行此分支。
        if (mapping == null) {
            // 创建并返回 String[0] 结果，字段值由当前表达式给出。
            return new String[0];
        }
        // 计算paths（String[]）：`mapping.path()`。
        String[] paths = mapping.path();
        // 返回条件判断结果：`paths.length == 0 ? mapping.value() : paths`。
        return paths.length == 0 ? mapping.value() : paths;
    }

    // 拼接控制器和方法的路径部分，供版本前缀校验使用。
    private String join(String classPath, String methodPath) {
        // 根据 `classPath.endsWith("/") && methodPath.startsWith("/")` 决定是否执行此分支。
        if (classPath.endsWith("/") && methodPath.startsWith("/")) {
            // 返回 `classPath + methodPath.substring(1)`，作为当前方法的处理结果。
            return classPath + methodPath.substring(1);
        }
        // 根据 `!classPath.endsWith("/") && !methodPath.isEmpty() && !methodPath.startsWith("/")` 决定是否执行此分支。
        if (!classPath.endsWith("/") && !methodPath.isEmpty() && !methodPath.startsWith("/")) {
            // 返回 `classPath + "/" + methodPath`，作为当前方法的处理结果。
            return classPath + "/" + methodPath;
        }
        // 返回 `classPath + methodPath`，作为当前方法的处理结果。
        return classPath + methodPath;
    }

    // 判断组合接口路径是否使用约定的版本前缀。
    private boolean isVersioned(String path) {
        // 返回条件判断结果：`path.equals(API_PREFIX) || path.startsWith(API_PREFIX + "/")`。
        return path.equals(API_PREFIX) || path.startsWith(API_PREFIX + "/");
    }
}
