package bg.assetmanager.web.dto.vm;

import java.time.Instant;

public record ContainerConfigDto(
    Long id,
    String imageName,
    String imageTag,
    String portMappings,
    String envVars,
    String volumes,
    String restartPolicy,
    String networkMode,
    String resourceLimits,
    Instant createdAt,
    Instant updatedAt
) {}
