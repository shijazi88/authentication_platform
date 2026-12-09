import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// The MOTABIQ palette, as in the admin and client portals.
class Motabiq {
  static const navy = Color(0xFF003B73);
  static const azure = Color(0xFF2F7FC9);
  static const sky = Color(0xFF7FB3E6);
  static const deep = Color(0xFF06192E);
  static const green = Color(0xFF1F7A4D);
  static const amber = Color(0xFFF59E0B);
  static const rose = Color(0xFFDC2626);

  static const ink = Color(0xFF0F1218);
  static const inkMuted = Color(0xFF5B6076);
  static const inkDim = Color(0xFF8B8FA3);
  static const paper = Color(0xFFFAFBFC);
  static const paperElevated = Color(0xFFF1F4F9);

  static const night = Color(0xFF071322);
  static const nightSurface = Color(0xFF0C1E33);
  static const nightElevated = Color(0xFF12294A);
  static const nightText = Color(0xFFE6E8F2);
  static const nightMuted = Color(0xFF9AA3BA);

  /// Navy → azure, 135°: the brand gradient.
  static const gradient = LinearGradient(
    begin: AlignmentDirectional.topStart,
    end: AlignmentDirectional.bottomEnd,
    colors: [navy, azure],
  );

  /// Status bar over light / dark content: transparent, icons in contrast.
  static const overlayOnLight = SystemUiOverlayStyle(
    statusBarColor: Color(0x00000000),
    statusBarIconBrightness: Brightness.dark,
    statusBarBrightness: Brightness.light,
  );
  static const overlayOnDark = SystemUiOverlayStyle(
    statusBarColor: Color(0x00000000),
    statusBarIconBrightness: Brightness.light,
    statusBarBrightness: Brightness.dark,
  );

  static const deepGradient = LinearGradient(
    begin: Alignment.topCenter,
    end: Alignment.bottomCenter,
    colors: [deep, navy],
  );
}

/// Colors the screens need beyond Material's scheme.
@immutable
class MotabiqTones extends ThemeExtension<MotabiqTones> {
  const MotabiqTones({
    required this.muted,
    required this.dim,
    required this.border,
    required this.elevated,
    required this.success,
    required this.warning,
    required this.danger,
    required this.accentSoft,
  });

  final Color muted;
  final Color dim;
  final Color border;
  final Color elevated;
  final Color success;
  final Color warning;
  final Color danger;
  final Color accentSoft;

  @override
  MotabiqTones copyWith({
    Color? muted,
    Color? dim,
    Color? border,
    Color? elevated,
    Color? success,
    Color? warning,
    Color? danger,
    Color? accentSoft,
  }) => MotabiqTones(
    muted: muted ?? this.muted,
    dim: dim ?? this.dim,
    border: border ?? this.border,
    elevated: elevated ?? this.elevated,
    success: success ?? this.success,
    warning: warning ?? this.warning,
    danger: danger ?? this.danger,
    accentSoft: accentSoft ?? this.accentSoft,
  );

  @override
  MotabiqTones lerp(MotabiqTones? other, double t) => other ?? this;
}

extension MotabiqContext on BuildContext {
  MotabiqTones get tones => Theme.of(this).extension<MotabiqTones>()!;
  ColorScheme get colors => Theme.of(this).colorScheme;
  TextTheme get text => Theme.of(this).textTheme;
}

class MotabiqTheme {
  static ThemeData light(Locale locale) => _build(
    brightness: Brightness.light,
    locale: locale,
    scheme: const ColorScheme.light(
      primary: Motabiq.navy,
      onPrimary: Colors.white,
      primaryContainer: Color(0xFFE3EEF9),
      onPrimaryContainer: Motabiq.navy,
      secondary: Motabiq.azure,
      onSecondary: Colors.white,
      surface: Colors.white,
      onSurface: Motabiq.ink,
      surfaceContainerLowest: Motabiq.paper,
      surfaceContainerLow: Motabiq.paper,
      surfaceContainer: Motabiq.paperElevated,
      surfaceContainerHigh: Motabiq.paperElevated,
      error: Motabiq.rose,
      onError: Colors.white,
      outline: Color(0x1F0F1218),
      outlineVariant: Color(0x140F1218),
    ),
    background: Motabiq.paper,
    tones: const MotabiqTones(
      muted: Motabiq.inkMuted,
      dim: Motabiq.inkDim,
      border: Color(0x140F1218),
      elevated: Motabiq.paperElevated,
      success: Motabiq.green,
      warning: Color(0xFFB45309),
      danger: Motabiq.rose,
      accentSoft: Color(0xFFE3EEF9),
    ),
  );

  static ThemeData dark(Locale locale) => _build(
    brightness: Brightness.dark,
    locale: locale,
    scheme: const ColorScheme.dark(
      primary: Color(0xFF5A9FE0),
      onPrimary: Motabiq.deep,
      primaryContainer: Motabiq.nightElevated,
      onPrimaryContainer: Motabiq.sky,
      secondary: Motabiq.sky,
      onSecondary: Motabiq.deep,
      surface: Motabiq.nightSurface,
      onSurface: Motabiq.nightText,
      surfaceContainerLowest: Motabiq.night,
      surfaceContainerLow: Motabiq.night,
      surfaceContainer: Motabiq.nightElevated,
      surfaceContainerHigh: Motabiq.nightElevated,
      error: Color(0xFFF87171),
      onError: Motabiq.deep,
      outline: Color(0x26FFFFFF),
      outlineVariant: Color(0x14FFFFFF),
    ),
    background: Motabiq.night,
    tones: const MotabiqTones(
      muted: Motabiq.nightMuted,
      dim: Color(0xFF6B7591),
      border: Color(0x14FFFFFF),
      elevated: Motabiq.nightElevated,
      success: Color(0xFF4ADE80),
      warning: Motabiq.amber,
      danger: Color(0xFFF87171),
      accentSoft: Color(0xFF12294A),
    ),
  );

  static ThemeData _build({
    required Brightness brightness,
    required Locale locale,
    required ColorScheme scheme,
    required Color background,
    required MotabiqTones tones,
  }) {
    final arabic = locale.languageCode == 'ar';
    final family = arabic ? 'Cairo' : 'Inter';
    final base = ThemeData(brightness: brightness, useMaterial3: true, fontFamily: family, colorScheme: scheme);
    // Cairo sits taller than Inter: a little less line height keeps both rhythms equal.
    final height = arabic ? 1.35 : 1.4;
    final text = base.textTheme
        .copyWith(
          displaySmall: base.textTheme.displaySmall?.copyWith(
            fontWeight: FontWeight.w700,
            letterSpacing: arabic ? 0 : -0.5,
          ),
          headlineMedium: base.textTheme.headlineMedium?.copyWith(
            fontWeight: FontWeight.w700,
            letterSpacing: arabic ? 0 : -0.4,
          ),
          headlineSmall: base.textTheme.headlineSmall?.copyWith(
            fontWeight: FontWeight.w700,
            letterSpacing: arabic ? 0 : -0.3,
          ),
          titleLarge: base.textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w700),
          titleMedium: base.textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600),
          titleSmall: base.textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600),
          bodyLarge: base.textTheme.bodyLarge?.copyWith(height: height),
          bodyMedium: base.textTheme.bodyMedium?.copyWith(height: height, color: tones.muted),
          labelLarge: base.textTheme.labelLarge?.copyWith(fontWeight: FontWeight.w600, letterSpacing: 0),
        )
        .apply(fontFamily: family);
    final radius = BorderRadius.circular(14);
    return base.copyWith(
      scaffoldBackgroundColor: background,
      textTheme: text,
      extensions: [tones],
      appBarTheme: AppBarTheme(
        backgroundColor: background,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: false,
        foregroundColor: scheme.onSurface,
        titleTextStyle: text.titleLarge?.copyWith(color: scheme.onSurface),
      ),
      cardTheme: CardThemeData(
        color: scheme.surface,
        surfaceTintColor: Colors.transparent,
        elevation: 0,
        margin: EdgeInsets.zero,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: BorderSide(color: tones.border),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          minimumSize: const Size.fromHeight(54),
          shape: RoundedRectangleBorder(borderRadius: radius),
          textStyle: text.titleMedium?.copyWith(fontWeight: FontWeight.w600),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          minimumSize: const Size.fromHeight(54),
          shape: RoundedRectangleBorder(borderRadius: radius),
          side: BorderSide(color: scheme.outline),
          foregroundColor: scheme.onSurface,
          textStyle: text.titleMedium?.copyWith(fontWeight: FontWeight.w600),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(
          textStyle: text.labelLarge,
          shape: RoundedRectangleBorder(borderRadius: radius),
        ),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: scheme.surface,
        contentPadding: const EdgeInsets.symmetric(horizontal: 18, vertical: 18),
        border: OutlineInputBorder(
          borderRadius: radius,
          borderSide: BorderSide(color: scheme.outline),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: radius,
          borderSide: BorderSide(color: scheme.outline),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: radius,
          borderSide: BorderSide(color: scheme.primary, width: 1.6),
        ),
        errorBorder: OutlineInputBorder(
          borderRadius: radius,
          borderSide: BorderSide(color: scheme.error),
        ),
      ),
      navigationBarTheme: NavigationBarThemeData(
        backgroundColor: scheme.surface,
        surfaceTintColor: Colors.transparent,
        indicatorColor: tones.accentSoft,
        elevation: 0,
        height: 68,
        labelTextStyle: WidgetStateProperty.resolveWith(
          (s) => text.labelMedium?.copyWith(
            fontWeight: s.contains(WidgetState.selected) ? FontWeight.w600 : FontWeight.w500,
            color: s.contains(WidgetState.selected) ? scheme.primary : tones.muted,
          ),
        ),
        iconTheme: WidgetStateProperty.resolveWith(
          (s) => IconThemeData(color: s.contains(WidgetState.selected) ? scheme.primary : tones.muted),
        ),
      ),
      dividerTheme: DividerThemeData(color: tones.border, thickness: 1, space: 1),
      snackBarTheme: SnackBarThemeData(
        behavior: SnackBarBehavior.floating,
        shape: RoundedRectangleBorder(borderRadius: radius),
      ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: scheme.surface,
        surfaceTintColor: Colors.transparent,
        showDragHandle: true,
        shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(24))),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: scheme.surface,
        surfaceTintColor: Colors.transparent,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(22)),
      ),
      switchTheme: SwitchThemeData(
        thumbColor: WidgetStateProperty.resolveWith((s) => s.contains(WidgetState.selected) ? Colors.white : null),
        trackColor: WidgetStateProperty.resolveWith((s) => s.contains(WidgetState.selected) ? scheme.primary : null),
      ),
    );
  }
}
