package com.example.smartmall;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.auth.application.UserProfileService;
import com.example.smartmall.catalog.application.BrandWriteService;
import com.example.smartmall.catalog.application.ProductMediaWriteService;
import com.example.smartmall.catalog.application.ProductSkuWriteService;
import com.example.smartmall.trade.application.CartService;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class DeadHelperRemovalTests {

    @Test void cartServiceNoLongerDeclaresLockOwnedCart() {
        assertThat(names(CartService.class)).doesNotContain("lockOwnedCart");
    }

    @Test void cartServiceNoLongerDeclaresValidateAvailableQuantity() {
        assertThat(names(CartService.class)).doesNotContain("validateAvailableQuantity");
    }

    @Test void profileServiceNoLongerDeclaresRequireActive() {
        assertThat(names(UserProfileService.class)).doesNotContain("requireActive");
    }

    @Test void addressServiceNoLongerDeclaresRequireActiveUser() {
        assertThat(names(UserAddressService.class)).doesNotContain("requireActiveUser");
    }

    @Test void addressServiceNoLongerDeclaresRequireOwnedAddress() {
        assertThat(names(UserAddressService.class)).doesNotContain("requireOwnedAddress");
    }

    @Test void brandWriteServiceNoLongerDeclaresRequireForUpdate() {
        assertThat(names(BrandWriteService.class)).doesNotContain("requireForUpdate");
    }

    @Test void productMediaWriteServiceNoLongerDeclaresRequireEditableProductOrRequireFile() {
        assertThat(names(ProductMediaWriteService.class))
                .doesNotContain("requireEditableProduct", "requireFile");
    }

    @Test void productSkuWriteServiceNoLongerDeclaresRequireEditableProduct() {
        assertThat(names(ProductSkuWriteService.class)).doesNotContain("requireEditableProduct");
    }

    private static Set<String> names(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods()).map(Method::getName).collect(Collectors.toSet());
    }
}
