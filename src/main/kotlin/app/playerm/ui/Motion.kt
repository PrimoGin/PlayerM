package app.playerm.ui

import androidx.compose.animation.core.CubicBezierEasing

// Đường cong chuyển động theo token của Lucian UX/UI Prompt (--ux-ease, --ux-spring) và các phần tử đã chuyển.
val UxEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
val UxSpring = CubicBezierEasing(0.34f, 1.45f, 0.64f, 1f)
val PopSpring = CubicBezierEasing(0.34f, 1.7f, 0.5f, 1f)
val PanelSpring = CubicBezierEasing(0.34f, 1.5f, 0.5f, 1f)
val ToastSpring = CubicBezierEasing(0.3f, 1.42f, 0.52f, 1f)
