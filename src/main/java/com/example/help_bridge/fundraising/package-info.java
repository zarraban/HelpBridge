@ApplicationModule(
        allowedDependencies = {"common::audit", "common::cache", "common::web"},
        type = ApplicationModule.Type.OPEN
)
package com.example.help_bridge.fundraising;

import org.springframework.modulith.ApplicationModule;
