// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 DbType，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.annotation.DbType;
// 引入 MybatisPlusInterceptor，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
// 引入 PaginationInnerInterceptor，用于当前实现所需的第三方类型。
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 注册 MyBatis-Plus 拦截器，并为 MySQL 配置分页及单页数量边界。
public class MybatisPlusConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 注册 MySQL 分页拦截器，并应用最大页大小限制。
    MybatisPlusInterceptor mybatisPlusInterceptor() {
        // 创建interceptor（MybatisPlusInterceptor），初始化参数见当前表达式。
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 创建pagination（PaginationInnerInterceptor），初始化参数见当前表达式。
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 通过 `pagination.setMaxLimit(200L)` 完成当前依赖调用或数据转换。
        pagination.setMaxLimit(200L);
        // 通过 `pagination.setOverflow(false)` 完成当前依赖调用或数据转换。
        pagination.setOverflow(false);
        // 通过 `interceptor.addInnerInterceptor(pagination)` 完成当前依赖调用或数据转换。
        interceptor.addInnerInterceptor(pagination);
        // 返回 interceptor，作为当前方法的处理结果。
        return interceptor;
    }
}
