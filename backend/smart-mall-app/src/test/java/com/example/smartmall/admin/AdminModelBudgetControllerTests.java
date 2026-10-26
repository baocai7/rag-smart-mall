package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminModelBudgetController;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import java.lang.reflect.Method;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminModelBudgetControllerTests {
    private final ModelCallBudgetStatusPort status = mock(ModelCallBudgetStatusPort.class);
    private final AdminModelBudgetController controller = new AdminModelBudgetController(status);

    @Test
    void mapsCountersAndResetBoundaryWithoutProviderConfiguration() {
        Instant resetsAt = Instant.parse("2026-10-21T00:00:00Z");
        when(status.snapshot()).thenReturn(new ModelCallBudgetSnapshot(200, 13, 1000, 44, resetsAt));

        var response = controller.snapshot();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody().data().chatLimit()).isEqualTo(200);
        assertThat(response.getBody().data().chatUsed()).isEqualTo(13);
        assertThat(response.getBody().data().embeddingUsed()).isEqualTo(44);
        assertThat(response.getBody().data().resetsAt()).isEqualTo(resetsAt);
    }

    @Test
    void controllerRequiresConfigManageAuthority() throws Exception {
        PreAuthorize classAnnotation = AdminModelBudgetController.class.getAnnotation(PreAuthorize.class);
        assertThat(classAnnotation.value()).isEqualTo("hasAuthority('config:manage')");
        Method method = AdminModelBudgetController.class.getDeclaredMethod("snapshot");
        assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
    }
}
