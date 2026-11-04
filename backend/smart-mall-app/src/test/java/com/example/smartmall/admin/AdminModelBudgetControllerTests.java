package com.example.smartmall.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.smartmall.admin.api.AdminModelBudgetController;
import com.example.smartmall.admin.application.ModelBudgetSnapshotService;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import java.lang.reflect.Method;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class AdminModelBudgetControllerTests {
    private final ModelBudgetSnapshotService service = mock(ModelBudgetSnapshotService.class);
    private final AdminModelBudgetController controller = new AdminModelBudgetController(service);

    @Test
    void mapsCountersAndResetBoundaryWithoutProviderConfiguration() {
        Instant resetsAt = Instant.parse("2026-10-21T00:00:00Z");
        when(service.read()).thenReturn(new ModelCallBudgetSnapshot(200, 13, 1000, 44, resetsAt));

        var response = controller.snapshot();

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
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
