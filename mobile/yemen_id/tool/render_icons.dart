// Renders the app icon from the MOTABIQ mark: `flutter test tool/render_icons.dart`.
// Writes build/icons/icon-1024.png (full bleed, for iOS and legacy Android) and
// build/icons/foreground-432.png (white mark on transparent, Android adaptive icon).
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter_svg/flutter_svg.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('render icons', () async {
    final svg = File('assets/brand/motabiq-mark.svg').readAsStringSync();
    final mark = await vg.loadPicture(SvgStringLoader(svg), null);

    Future<void> render(String path, int size,
        {required bool background, required double markShare, Color markColor = Colors.white}) async {
      final recorder = ui.PictureRecorder();
      final canvas = Canvas(recorder);
      final full = Rect.fromLTWH(0, 0, size.toDouble(), size.toDouble());
      if (background) {
        canvas.drawRect(
          full,
          Paint()
            ..shader = const LinearGradient(
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
              colors: [Color(0xFF003B73), Color(0xFF1F63A8), Color(0xFF2F7FC9)],
            ).createShader(full),
        );
      }
      final target = size * markShare;
      final scale = target / mark.size.longestSide;
      canvas
        ..save()
        ..translate((size - mark.size.width * scale) / 2, (size - mark.size.height * scale) / 2)
        ..scale(scale)
        ..saveLayer(Offset.zero & mark.size, Paint()..colorFilter = ColorFilter.mode(markColor, BlendMode.srcIn));
      canvas.drawPicture(mark.picture);
      canvas
        ..restore()
        ..restore();
      final image = await recorder.endRecording().toImage(size, size);
      final png = await image.toByteData(format: ui.ImageByteFormat.png);
      File(path)
        ..createSync(recursive: true)
        ..writeAsBytesSync(png!.buffer.asUint8List());
    }

    await render('build/icons/icon-1024.png', 1024, background: true, markShare: 0.56);
    // Adaptive icons: 108 dp canvas, keep the mark inside the 66 dp safe circle.
    await render('build/icons/foreground-432.png', 432, background: false, markShare: 0.42);
    // Launch screens: the navy mark on the light background.
    for (final scale in [1, 2, 3]) {
      await render('build/icons/launch@${scale}x.png', 96 * scale,
          background: false, markShare: 1, markColor: const Color(0xFF003B73));
    }
  });
}
