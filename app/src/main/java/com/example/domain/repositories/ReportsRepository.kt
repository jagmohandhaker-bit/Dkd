package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.domain.models.AdvancedBusinessAnalytics
import com.example.domain.models.GeneratedReport
import com.example.domain.models.ReportKind

interface ReportsRepository {
  suspend fun generateReport(
    kind: ReportKind,
    startMillis: Long,
    endMillis: Long,
  ): AppResult<GeneratedReport>

  suspend fun getAdvancedAnalytics(
    startMillis: Long,
    endMillis: Long,
  ): AppResult<AdvancedBusinessAnalytics>
}
