import 'dart:ui';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/theme/motabiq.dart';
import '../l10n/gen/app_localizations.dart';
import 'providers.dart';
import 'router.dart';

class YemenIdApp extends ConsumerStatefulWidget {
  const YemenIdApp({super.key});

  @override
  ConsumerState<YemenIdApp> createState() => _YemenIdAppState();
}

class _YemenIdAppState extends ConsumerState<YemenIdApp> {
  late final GoRouter _router = buildRouter(ref.read(sessionProvider));
  late final AppLifecycleListener _lifecycle = AppLifecycleListener(
    onHide: () => ref.read(sessionProvider).hidden(),
    onShow: () => ref.read(sessionProvider).shown(),
  );

  @override
  void initState() {
    super.initState();
    _lifecycle;
  }

  @override
  void dispose() {
    _lifecycle.dispose();
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final prefs = ref.watch(prefsProvider);
    final locale = effectiveLocale(prefs, PlatformDispatcher.instance.locale);
    return MaterialApp.router(
      title: 'Yemen ID',
      debugShowCheckedModeBanner: false,
      routerConfig: _router,
      locale: locale,
      supportedLocales: L10n.supportedLocales,
      localizationsDelegates: L10n.localizationsDelegates,
      theme: MotabiqTheme.light(locale),
      darkTheme: MotabiqTheme.dark(locale),
      themeMode: prefs.themeMode,
      // Status bar icons follow the theme; dark screens (welcome, scanner) override it.
      builder: (context, child) => AnnotatedRegion<SystemUiOverlayStyle>(
        value: Theme.of(context).brightness == Brightness.dark ? Motabiq.overlayOnDark : Motabiq.overlayOnLight,
        child: child!,
      ),
    );
  }
}
