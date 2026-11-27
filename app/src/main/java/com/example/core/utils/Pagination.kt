package com.example.core.utils

data class PageRequest(
  val page: Int = 0,
  val pageSize: Int = 50,
  val query: String = "",
  val fromDateMillis: Long? = null,
  val toDateMillis: Long? = null,
) {
  init {
    require(page >= 0) { "Page index must be non-negative" }
    require(pageSize in 1..200) { "Page size must be between 1 and 200" }
  }

  val offset: Int get() = page * pageSize
}

data class PagedResult<T>(
  val items: List<T>,
  val totalCount: Int,
  val page: Int,
  val pageSize: Int,
) {
  val hasNextPage: Boolean get() = ((page + 1) * pageSize) < totalCount
}
