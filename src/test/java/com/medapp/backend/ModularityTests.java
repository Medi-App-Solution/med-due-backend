package com.medapp.backend;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModularityTests {

    static final ApplicationModules modules = ApplicationModules.of(MedDueBackendApplication.class);

    @Test
    void verifiesModularStructure() {
        modules.verify();
    }
}
