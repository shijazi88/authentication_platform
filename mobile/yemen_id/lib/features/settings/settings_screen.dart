import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../app/providers.dart';
import '../../core/config.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

class SettingsScreen extends ConsumerStatefulWidget {
  const SettingsScreen({super.key});

  @override
  ConsumerState<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends ConsumerState<SettingsScreen> {
  bool? _hardware;

  @override
  void initState() {
    super.initState();
    ref
        .read(deviceKeysProvider)
        .isHardwareBacked()
        .then((v) {
          if (mounted) setState(() => _hardware = v);
        })
        .catchError((Object _) {});
  }

  Future<void> _remove() async {
    final t = L10n.of(context);
    final sure = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(t.removeTitle),
        content: Text(t.removeBody),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: Text(t.cancel)),
          TextButton(
            style: TextButton.styleFrom(foregroundColor: context.tones.danger),
            onPressed: () => Navigator.pop(context, true),
            child: Text(t.remove),
          ),
        ],
      ),
    );
    if (sure == true) await ref.read(sessionProvider).removeFromPhone();
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final prefs = ref.watch(prefsProvider);
    final session = ref.watch(sessionProvider);
    final notifier = ref.read(prefsProvider.notifier);
    return Scaffold(
      appBar: AppBar(title: Text(t.settingsTitle)),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 4, 16, 32),
        children: [
          GradientPanel(
            padding: const EdgeInsets.all(20),
            child: Row(
              children: [
                const BrandMark(size: 40, color: Colors.white),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(t.appName, style: context.text.titleLarge?.copyWith(color: Colors.white)),
                      if (session.numberLast4 != null)
                        Directionality(
                          textDirection: TextDirection.ltr,
                          child: Text(
                            '••••-••••-${session.numberLast4}',
                            style: context.text.bodyMedium?.copyWith(color: Motabiq.sky),
                          ),
                        ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          _Section(t.language, [
            _Choice<Locale?>(
              value: prefs.locale,
              options: {null: t.languageSystem, const Locale('ar'): t.arabic, const Locale('en'): t.english},
              onChanged: notifier.setLocale,
            ),
          ]),
          _Section(t.appearance, [
            _Choice<ThemeMode>(
              value: prefs.themeMode,
              options: {ThemeMode.system: t.themeSystem, ThemeMode.light: t.themeLight, ThemeMode.dark: t.themeDark},
              onChanged: notifier.setThemeMode,
            ),
          ]),
          _Section(t.security, [
            SwitchListTile(
              value: prefs.biometric,
              onChanged: notifier.setBiometric,
              title: Text(t.biometricUnlock),
              secondary: const Icon(Icons.fingerprint_rounded),
            ),
            ListTile(leading: const Icon(Icons.lock_outline_rounded), title: Text(t.lockNow), onTap: session.lock),
            ListTile(
              leading: Icon(_hardware == true ? Icons.verified_user_outlined : Icons.shield_outlined),
              title: Text(t.deviceLabel),
              subtitle: Text(_hardware == null ? '' : (_hardware! ? t.hardwareKey : t.softwareKey)),
            ),
          ]),
          _Section(t.about, [
            ListTile(
              leading: const BrandMark(size: 24),
              title: Text(t.poweredBy),
              subtitle: Text(t.version(AppConfig.version)),
            ),
            if (!kReleaseMode)
              ListTile(
                leading: const Icon(Icons.dns_outlined),
                title: Text(t.serverLabel),
                subtitle: const Directionality(textDirection: TextDirection.ltr, child: Text(AppConfig.apiBaseUrl)),
                trailing: ref.read(identitySdkProvider).isDemo ? const DemoBadge() : null,
              ),
          ]),
          const SizedBox(height: 24),
          OutlinedButton.icon(
            style: OutlinedButton.styleFrom(
              foregroundColor: context.tones.danger,
              side: BorderSide(color: context.tones.danger.withValues(alpha: 0.4)),
            ),
            onPressed: _remove,
            icon: const Icon(Icons.phonelink_erase_rounded),
            label: Text(t.removeTitle),
          ),
        ],
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section(this.title, this.children);

  final String title;
  final List<Widget> children;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: 24),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsetsDirectional.only(start: 4, bottom: 8),
          child: Text(title, style: context.text.labelLarge?.copyWith(color: context.tones.muted)),
        ),
        Card(
          clipBehavior: Clip.antiAlias,
          child: Column(children: children),
        ),
      ],
    ),
  );
}

/// A segmented choice that fills the card's width.
class _Choice<T> extends StatelessWidget {
  const _Choice({required this.value, required this.options, required this.onChanged});

  final T value;
  final Map<T, String> options;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.all(8),
    child: Row(
      children: [
        for (final e in options.entries)
          Expanded(
            child: Padding(
              padding: const EdgeInsets.all(2),
              child: Material(
                color: e.key == value ? context.colors.primary : Colors.transparent,
                borderRadius: BorderRadius.circular(12),
                child: InkWell(
                  borderRadius: BorderRadius.circular(12),
                  onTap: () => onChanged(e.key),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 12),
                    child: Text(
                      e.value,
                      textAlign: TextAlign.center,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: context.text.labelLarge?.copyWith(
                        color: e.key == value ? context.colors.onPrimary : context.colors.onSurface,
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
      ],
    ),
  );
}
