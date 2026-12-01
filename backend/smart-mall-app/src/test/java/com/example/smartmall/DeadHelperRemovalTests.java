// 声明 com.example.smartmall 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 UserAddressService，用于项目内模块类型。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 UserProfileService，用于项目内模块类型。
import com.example.smartmall.auth.application.UserProfileService;
// 引入 BrandWriteService，用于项目内模块类型。
import com.example.smartmall.catalog.application.BrandWriteService;
// 引入 ProductMediaWriteService，用于项目内模块类型。
import com.example.smartmall.catalog.application.ProductMediaWriteService;
// 引入 ProductSkuWriteService，用于项目内模块类型。
import com.example.smartmall.catalog.application.ProductSkuWriteService;
// 引入 CartService，用于项目内模块类型。
import com.example.smartmall.trade.application.CartService;
// 引入 Method，用于反射访问与代理调用。
import java.lang.reflect.Method;
// 引入 Arrays，用于集合、空值包装或通用工具。
import java.util.Arrays;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Collectors，用于集合、空值包装或通用工具。
import java.util.stream.Collectors;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 DeadHelperRemoval 的实现、边界和失败处理；下方用例给出具体场景。
class DeadHelperRemovalTests {

    // 标记一个由 JUnit 执行的测试场景。
    @Test void cartServiceNoLongerDeclaresLockOwnedCart() {
        // 开始校验实际结果 names(CartService.class)).doesNotContain("lockOwnedCart")，后续链式断言给出期望。
        assertThat(names(CartService.class)).doesNotContain("lockOwnedCart");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void cartServiceNoLongerDeclaresValidateAvailableQuantity() {
        // 开始校验实际结果 names(CartService.class)).doesNotContain("validateAvailableQuantity")，后续链式断言给出期望。
        assertThat(names(CartService.class)).doesNotContain("validateAvailableQuantity");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void profileServiceNoLongerDeclaresRequireActive() {
        // 开始校验实际结果 names(UserProfileService.class)).doesNotContain("requireActive")，后续链式断言给出期望。
        assertThat(names(UserProfileService.class)).doesNotContain("requireActive");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void addressServiceNoLongerDeclaresRequireActiveUser() {
        // 开始校验实际结果 names(UserAddressService.class)).doesNotContain("requireActiveUser")，后续链式断言给出期望。
        assertThat(names(UserAddressService.class)).doesNotContain("requireActiveUser");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void addressServiceNoLongerDeclaresRequireOwnedAddress() {
        // 开始校验实际结果 names(UserAddressService.class)).doesNotContain("requireOwnedAddress")，后续链式断言给出期望。
        assertThat(names(UserAddressService.class)).doesNotContain("requireOwnedAddress");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void brandWriteServiceNoLongerDeclaresRequireForUpdate() {
        // 开始校验实际结果 names(BrandWriteService.class)).doesNotContain("requireForUpdate")，后续链式断言给出期望。
        assertThat(names(BrandWriteService.class)).doesNotContain("requireForUpdate");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void productMediaWriteServiceNoLongerDeclaresRequireEditableProductOrRequireFile() {
        // 开始校验实际结果 names(ProductMediaWriteService.class))，后续链式断言给出期望。
        assertThat(names(ProductMediaWriteService.class))
                // 断言结果不含指定字段或内部细节，检查响应边界或脱敏。
                .doesNotContain("requireEditableProduct", "requireFile");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test void productSkuWriteServiceNoLongerDeclaresRequireEditableProduct() {
        // 开始校验实际结果 names(ProductSkuWriteService.class)).doesNotContain("requireEditableProduct")，后续链式断言给出期望。
        assertThat(names(ProductSkuWriteService.class)).doesNotContain("requireEditableProduct");
    }

    // 通过反射收集当前类型声明的方法名，供废弃方法移除检查使用。
    private static Set<String> names(Class<?> type) {
        // 返回 `Arrays.stream(type.getDeclaredMethods()).map(Method::getName).collect(Collectors.toSet())`，作为当前方法的处理结果。
        return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).collect(Collectors.toSet());
    }
}
