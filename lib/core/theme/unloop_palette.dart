import 'package:flutter/material.dart';

/// Warm Editorial analog-print color tokens and typography helpers for Unloop.
abstract final class UnloopPalette {
  static const Color canvas = Color(0xFFFBF6F5);
  static const Color canvasWarm = Color(0xFFF6F2EA);
  static const Color card = Color(0xFFFFFFFF);
  static const Color cardTint = Color(0xFFFFFDF9);
  static const Color cardBlush = Color(0xFFFDF0EE);

  static const Color border = Color(0xFFEFE5E1);
  static const Color borderWarm = Color(0xFFE4DDD0);

  static const Color ink = Color(0xFF221A1A);
  static const Color muted = Color(0xFF8F8282);

  static const Color coral = Color(0xFFE85A4F);
  static const Color coralBright = Color(0xFFFF5353);
  static const Color moss = Color(0xFF14B8A6);
  static const Color sage = Color(0xFF6F8F6A);
  static const Color amber = Color(0xFFF5A524);
  static const Color ochre = Color(0xFFD9A441);

  static const Color mossTint = Color(0xFFE8F7F4);
  static const Color amberTint = Color(0xFFFEF5E4);
  static const Color coralTint = Color(0xFFFDECEB);

  static const List<FontFeature> tabularDigits = [
    FontFeature.tabularFigures(),
  ];
}
