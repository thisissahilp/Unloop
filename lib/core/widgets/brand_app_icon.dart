import 'package:flutter/material.dart';

enum BrandFeedType {
  instagram,
  youtube,
  snapchat,
  browser,
}

/// Renders crisp brand icon artwork for Unloop's four monitored feed sources.
class BrandAppIcon extends StatelessWidget {
  const BrandAppIcon({
    super.key,
    required this.type,
    this.size = 34,
  });

  final BrandFeedType type;
  final double size;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: size,
      height: size,
      child: CustomPaint(
        painter: _BrandIconPainter(type),
      ),
    );
  }
}

class _BrandIconPainter extends CustomPainter {
  const _BrandIconPainter(this.type);

  final BrandFeedType type;

  @override
  void paint(Canvas canvas, Size size) {
    switch (type) {
      case BrandFeedType.instagram:
        _paintInstagram(canvas, size);
      case BrandFeedType.youtube:
        _paintYouTube(canvas, size);
      case BrandFeedType.snapchat:
        _paintSnapchat(canvas, size);
      case BrandFeedType.browser:
        _paintGlobe(canvas, size);
    }
  }

  void _paintInstagram(Canvas canvas, Size size) {
    final rect = Offset.zero & size;
    final rrect = RRect.fromRectAndRadius(
      rect,
      Radius.circular(size.width * 0.24),
    );
    final bgPaint = Paint()
      ..shader = const LinearGradient(
        begin: Alignment.bottomLeft,
        end: Alignment.topRight,
        colors: [
          Color(0xFFFEDA75),
          Color(0xFFFA7E1E),
          Color(0xFFD62976),
          Color(0xFF962FBF),
          Color(0xFF4F5BD5),
        ],
      ).createShader(rect);
    canvas.drawRRect(rrect, bgPaint);

    final strokeWidth = size.width * 0.085;
    final whiteStroke = Paint()
      ..color = Colors.white
      ..style = PaintingStyle.stroke
      ..strokeWidth = strokeWidth;

    final innerRRect = RRect.fromRectAndRadius(
      Rect.fromCenter(
        center: rect.center,
        width: size.width * 0.60,
        height: size.height * 0.60,
      ),
      Radius.circular(size.width * 0.16),
    );
    canvas.drawRRect(innerRRect, whiteStroke);
    canvas.drawCircle(rect.center, size.width * 0.145, whiteStroke);
    canvas.drawCircle(
      Offset(size.width * 0.69, size.height * 0.31),
      size.width * 0.048,
      Paint()..color = Colors.white,
    );
  }

  void _paintYouTube(Canvas canvas, Size size) {
    final w = size.width;
    final h = size.height;
    final boxHeight = h * 0.70;
    final rect = Rect.fromCenter(
      center: Offset(w / 2, h / 2),
      width: w,
      height: boxHeight,
    );
    final rrect = RRect.fromRectAndRadius(
      rect,
      Radius.circular(w * 0.22),
    );
    canvas.drawRRect(rrect, Paint()..color = const Color(0xFFFF0000));

    final playPath = Path()
      ..moveTo(w * 0.41, h * 0.34)
      ..lineTo(w * 0.41, h * 0.66)
      ..lineTo(w * 0.67, h * 0.50)
      ..close();
    canvas.drawPath(playPath, Paint()..color = Colors.white);
  }

  void _paintSnapchat(Canvas canvas, Size size) {
    final w = size.width;
    final h = size.height;
    final rect = Offset.zero & size;
    final rrect = RRect.fromRectAndRadius(
      rect,
      Radius.circular(w * 0.24),
    );
    canvas.drawRRect(rrect, Paint()..color = const Color(0xFFFFFC00));

    // Classic ghost silhouette
    final ghost = Path()
      ..moveTo(w * 0.50, h * 0.18)
      ..cubicTo(w * 0.64, h * 0.18, w * 0.70, h * 0.28, w * 0.69, h * 0.41)
      ..lineTo(w * 0.69, h * 0.45)
      ..cubicTo(w * 0.74, h * 0.44, w * 0.78, h * 0.47, w * 0.75, h * 0.51)
      ..cubicTo(w * 0.73, h * 0.54, w * 0.70, h * 0.54, w * 0.69, h * 0.55)
      ..cubicTo(w * 0.73, h * 0.63, w * 0.79, h * 0.67, w * 0.83, h * 0.69)
      ..cubicTo(w * 0.78, h * 0.73, w * 0.72, h * 0.74, w * 0.67, h * 0.74)
      ..cubicTo(w * 0.65, h * 0.79, w * 0.59, h * 0.81, w * 0.50, h * 0.81)
      ..cubicTo(w * 0.41, h * 0.81, w * 0.35, h * 0.79, w * 0.33, h * 0.74)
      ..cubicTo(w * 0.28, h * 0.74, w * 0.22, h * 0.73, w * 0.17, h * 0.69)
      ..cubicTo(w * 0.21, h * 0.67, w * 0.27, h * 0.63, w * 0.31, h * 0.55)
      ..cubicTo(w * 0.30, h * 0.54, w * 0.27, h * 0.54, w * 0.25, h * 0.51)
      ..cubicTo(w * 0.22, h * 0.47, w * 0.26, h * 0.44, w * 0.31, h * 0.45)
      ..lineTo(w * 0.31, h * 0.41)
      ..cubicTo(w * 0.30, h * 0.28, w * 0.36, h * 0.18, w * 0.50, h * 0.18)
      ..close();

    canvas.drawPath(ghost, Paint()..color = Colors.white);
    canvas.drawPath(
      ghost,
      Paint()
        ..color = Colors.black
        ..style = PaintingStyle.stroke
        ..strokeWidth = w * 0.055
        ..strokeJoin = StrokeJoin.round,
    );
  }

  void _paintGlobe(Canvas canvas, Size size) {
    final center = Offset(size.width / 2, size.height / 2);
    final radius = size.width * 0.47;

    canvas.save();
    canvas.clipPath(
      Path()..addOval(Rect.fromCircle(center: center, radius: radius)),
    );

    final oceanPaint = Paint()
      ..shader = const LinearGradient(
        begin: Alignment.topLeft,
        end: Alignment.bottomRight,
        colors: [
          Color(0xFF4BA3F7),
          Color(0xFF1D6FD8),
        ],
      ).createShader(Rect.fromCircle(center: center, radius: radius));
    canvas.drawCircle(center, radius, oceanPaint);

    final landPaint = Paint()..color = const Color(0xFF34C759);
    final land1 = Path()
      ..moveTo(size.width * 0.12, size.height * 0.25)
      ..cubicTo(
        size.width * 0.36,
        size.height * 0.16,
        size.width * 0.46,
        size.height * 0.34,
        size.width * 0.34,
        size.height * 0.50,
      )
      ..cubicTo(
        size.width * 0.46,
        size.height * 0.62,
        size.width * 0.35,
        size.height * 0.84,
        size.width * 0.20,
        size.height * 0.78,
      )
      ..close();
    final land2 = Path()
      ..moveTo(size.width * 0.56, size.height * 0.18)
      ..cubicTo(
        size.width * 0.84,
        size.height * 0.20,
        size.width * 0.92,
        size.height * 0.48,
        size.width * 0.74,
        size.height * 0.66,
      )
      ..cubicTo(
        size.width * 0.60,
        size.height * 0.72,
        size.width * 0.54,
        size.height * 0.46,
        size.width * 0.56,
        size.height * 0.18,
      )
      ..close();
    canvas.drawPath(land1, landPaint);
    canvas.drawPath(land2, landPaint);
    canvas.restore();

    canvas.drawCircle(
      center,
      radius,
      Paint()
        ..color = const Color(0xFF1A5FB4).withValues(alpha: 0.25)
        ..style = PaintingStyle.stroke
        ..strokeWidth = 1.0,
    );
  }

  @override
  bool shouldRepaint(covariant _BrandIconPainter oldDelegate) =>
      oldDelegate.type != type;
}
