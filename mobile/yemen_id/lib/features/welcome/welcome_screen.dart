import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

class WelcomeScreen extends ConsumerWidget {
  const WelcomeScreen({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = L10n.of(context);
    final arabic = Localizations.localeOf(context).languageCode == 'ar';
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: Motabiq.overlayOnDark,
      child: Scaffold(
        body: DecoratedBox(
          decoration: const BoxDecoration(gradient: Motabiq.deepGradient),
          child: Stack(
            children: [
              const PositionedDirectional(
                top: -40,
                end: -70,
                child: Opacity(opacity: 0.07, child: BrandMark(size: 300, color: Colors.white)),
              ),
              SafeArea(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(24, 12, 24, 16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Row(
                        children: [
                          const BrandMark(size: 34, color: Colors.white),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(t.appName, style: context.text.titleMedium?.copyWith(color: Colors.white)),
                                Text(
                                  t.poweredBy,
                                  style: context.text.labelSmall?.copyWith(
                                    color: Motabiq.sky,
                                    letterSpacing: arabic ? 0 : 0.4,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          TextButton(
                            style: TextButton.styleFrom(foregroundColor: Colors.white),
                            onPressed: () => ref.read(prefsProvider.notifier).setLocale(Locale(arabic ? 'en' : 'ar')),
                            child: Text(arabic ? 'English' : 'العربية'),
                          ),
                        ],
                      ),
                      const Spacer(),
                      Text(
                        t.welcomeTitle,
                        style: context.text.displaySmall?.copyWith(color: Colors.white, height: arabic ? 1.3 : 1.12),
                      ),
                      const SizedBox(height: 14),
                      Text(
                        t.welcomeBody,
                        style: context.text.bodyLarge?.copyWith(color: Colors.white.withValues(alpha: 0.78)),
                      ),
                      const SizedBox(height: 28),
                      for (final (icon, text) in [
                        (Icons.verified_user_outlined, t.welcomePoint1),
                        (Icons.tune_rounded, t.welcomePoint2),
                        (Icons.bolt_rounded, t.welcomePoint3),
                      ])
                        Padding(
                          padding: const EdgeInsets.only(bottom: 14),
                          child: Row(
                            children: [
                              Container(
                                width: 36,
                                height: 36,
                                decoration: BoxDecoration(
                                  color: Colors.white.withValues(alpha: 0.1),
                                  borderRadius: BorderRadius.circular(11),
                                ),
                                child: Icon(icon, size: 19, color: Motabiq.sky),
                              ),
                              const SizedBox(width: 14),
                              Expanded(
                                child: Text(text, style: context.text.bodyLarge?.copyWith(color: Colors.white)),
                              ),
                            ],
                          ),
                        ),
                      const SizedBox(height: 18),
                      FilledButton(
                        style: FilledButton.styleFrom(backgroundColor: Colors.white, foregroundColor: Motabiq.navy),
                        onPressed: () => context.push('/enroll'),
                        child: Text(t.getStarted),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
