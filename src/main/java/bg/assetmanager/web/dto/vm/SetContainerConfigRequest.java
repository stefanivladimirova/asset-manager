package bg.assetmanager.web.dto.vm;

import jakarta.validation.constraints.NotBlank;

public record SetContainerConfigRequest(
    @NotBlank String imageName,
    String imageTag,
    String portMappings,   // JSON string: [{hostPort, containerPort, protocol}]
    String envVars,        // JSON string: {KEY: value}
    String volumes,        // JSON string: [{hostPath, containerPath, readOnly}]
    String restartPolicy,
    String networkMode,
    String resourceLimits  // JSON string
) {}
