package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Build-time guard against REST endpoints escaping the frozen /api/v1 namespace. */
class ApiVersionContractTests {

    private static final String CONTROLLER_PATTERN =
            "classpath*:com/example/smartmall/**/*.class";
    private static final String API_PREFIX = "/api/v1";

    @Test
    void everyRestControllerMappingUsesTheVersionedApiPrefix() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        CachingMetadataReaderFactory metadataReaderFactory = new CachingMetadataReaderFactory(resolver);
        List<String> violations = new ArrayList<>();
        int controllers = 0;

        for (Resource resource : resolver.getResources(CONTROLLER_PATTERN)) {
            var metadata = metadataReaderFactory.getMetadataReader(resource);
            var annotations = metadata.getAnnotationMetadata();
            if (!annotations.hasAnnotation(RestController.class.getName())
                    && !annotations.hasMetaAnnotation(RestController.class.getName())) {
                continue;
            }
            String className = metadata.getClassMetadata().getClassName();
            Class<?> controller = Class.forName(className, false, getClass().getClassLoader());
            if (!AnnotatedElementUtils.hasAnnotation(controller, RestController.class)) {
                continue;
            }
            controllers++;
            RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
            String[] classPaths = paths(classMapping);
            if (classPaths.length == 0) {
                violations.add(controller.getName() + " has no class-level request mapping");
                continue;
            }

            boolean hasMethodMapping = false;
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping methodMapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                String[] methodPaths = paths(methodMapping);
                if (methodPaths.length == 0) {
                    continue;
                }
                hasMethodMapping = true;
                for (String classPath : classPaths) {
                    for (String methodPath : methodPaths) {
                        String fullPath = join(classPath, methodPath);
                        if (!isVersioned(fullPath)) {
                            violations.add(controller.getSimpleName() + "#" + method.getName() + " maps " + fullPath);
                        }
                    }
                }
            }

            if (!hasMethodMapping) {
                for (String classPath : classPaths) {
                    if (!isVersioned(classPath)) {
                        violations.add(controller.getSimpleName() + " maps " + classPath);
                    }
                }
            }
        }

        assertThat(controllers).as("REST controllers discovered under the application package").isPositive();
        assertThat(violations).as("REST endpoint paths must remain under /api/v1").isEmpty();
    }

    private String[] paths(RequestMapping mapping) {
        if (mapping == null) {
            return new String[0];
        }
        String[] paths = mapping.path();
        return paths.length == 0 ? mapping.value() : paths;
    }

    private String join(String classPath, String methodPath) {
        if (classPath.endsWith("/") && methodPath.startsWith("/")) {
            return classPath + methodPath.substring(1);
        }
        if (!classPath.endsWith("/") && !methodPath.isEmpty() && !methodPath.startsWith("/")) {
            return classPath + "/" + methodPath;
        }
        return classPath + methodPath;
    }

    private boolean isVersioned(String path) {
        return path.equals(API_PREFIX) || path.startsWith(API_PREFIX + "/");
    }
}
