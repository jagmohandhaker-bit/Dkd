package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.domain.models.DashboardSummary

interface DashboardRepository {
  suspend fun getDashboardSummary(nowMillis: Long = System.currentTimeMillis()): AppResult<DashboardSummary>
}
