package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object AppDimensions {
  val SpaceXxs = 4.dp
  val SpaceXs = 8.dp
  val SpaceSm = 12.dp
  val SpaceMd = 16.dp
  val SpaceLg = 24.dp
  val SpaceXl = 32.dp
  val SpaceXxl = 48.dp

  val MinTouchTarget = 48.dp
  val ButtonHeight = 52.dp
  val CardCornerRadius = 14.dp
  val ButtonCornerRadius = 12.dp
  val InputCornerRadius = 12.dp
  val BadgeCornerRadius = 8.dp
  val MaxContentWidth = 640.dp
  val CardStrokeWidth = 1.dp
}

val DkdShapes =
  Shapes(
    small = RoundedCornerShape(AppDimensions.BadgeCornerRadius),
    medium = RoundedCornerShape(AppDimensions.CardCornerRadius),
    large = RoundedCornerShape(18.dp),
  )
