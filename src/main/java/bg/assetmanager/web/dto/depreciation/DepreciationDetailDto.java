package bg.assetmanager.web.dto.depreciation;

import java.math.BigDecimal;
import java.util.List;

/**
 * Пълен амортизационен отчет: summary + месечен план.
 */
public record DepreciationDetailDto(
    DepreciationReportDto summary,
    List<DepreciationScheduleEntryDto> schedule
) {}
