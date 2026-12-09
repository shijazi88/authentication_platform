import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:intl/intl.dart' show Bidi;

import '../../app/providers.dart';
import '../../core/api/cid_api.dart';
import '../../core/errors.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';
import '../common/fingerprint.dart';
import '../common/labels.dart';

/// A confirmation request (spec §4.4): one or more steps — approve in the app,
/// fingerprint, or a code given to the provider.
class ChallengeScreen extends ConsumerStatefulWidget {
  const ChallengeScreen({super.key, required this.id});

  final String id;

  @override
  ConsumerState<ChallengeScreen> createState() => _ChallengeScreenState();
}

class _ChallengeScreenState extends ConsumerState<ChallengeScreen> {
  ChallengeView? _c;
  Object? _loadError;
  bool _busy = false;
  String? _error;
  ({ResultKind kind, String title, String body})? _result;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final c = await ref.read(cidApiProvider).challenge(widget.id);
      if (mounted) setState(() => (_c = c, _loadError = null));
    } catch (e) {
      if (mounted) setState(() => _loadError = e);
    }
  }

  Future<void> _decide(bool approve) async {
    final t = L10n.of(context);
    final c = _c!;
    setState(() => (_busy = true, _error = null));
    try {
      FingerprintCapture? capture;
      if (approve && c.currentMethod == 'BIOMETRIC') {
        capture = await captureFingerprint(context, ref.read(identitySdkProvider));
        if (capture == null) {
          setState(() => _busy = false);
          return;
        }
      }
      final r = await ref.read(cidApiProvider).decideChallenge(c, approve: approve, fingerprint: capture);
      if (!mounted) return;
      if (r.status == 'PENDING') {
        // More steps, or another fingerprint try.
        await _load();
        setState(() {
          _busy = false;
          _error = r.result == 'NO_MATCH' ? '${t.fpNoMatch}\n${t.attemptsLeft(r.attemptsLeft)}' : null;
        });
        return;
      }
      setState(() {
        _busy = false;
        _result = switch (r.status) {
          'APPROVED' => (
            kind: ResultKind.success,
            title: t.approvedTitle,
            body: t.approvedChallengeBody(c.providerName),
          ),
          'REJECTED' => (kind: ResultKind.declined, title: t.declinedTitle, body: t.declinedBody),
          _ => (kind: ResultKind.failed, title: t.failedTitle, body: t.failedBody),
        };
      });
    } catch (e) {
      if (mounted) setState(() => (_busy = false, _error = errorText(t, e)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final result = _result;
    if (result != null) {
      return Scaffold(
        body: ResultView(
          kind: result.kind,
          title: result.title,
          body: result.body,
          action: FilledButton(onPressed: () => context.pop(), child: Text(t.done)),
        ),
      );
    }
    final c = _c;
    return Scaffold(
      appBar: AppBar(title: Text(t.confirmRequest)),
      body: c == null
          ? Center(
              child: _loadError == null
                  ? const CircularProgressIndicator()
                  : EmptyState(icon: Icons.inbox_outlined, title: errorText(t, _loadError!), body: ''),
            )
          : FlowLayout(
              actions: _actions(t, c),
              children: [
                GradientPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Container(
                            width: 44,
                            height: 44,
                            decoration: BoxDecoration(
                              color: Colors.white.withValues(alpha: 0.16),
                              borderRadius: BorderRadius.circular(13),
                            ),
                            child: Icon(actionIcon(c.actionType), color: Colors.white),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Text(
                              t.challengeAsks(c.providerName),
                              style: context.text.titleMedium?.copyWith(color: Colors.white.withValues(alpha: 0.9)),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 18),
                      Text(actionLabel(t, c.actionType), style: context.text.titleLarge?.copyWith(color: Colors.white)),
                      if (c.display['amount'] != null) ...[
                        const SizedBox(height: 6),
                        Directionality(
                          textDirection: TextDirection.ltr,
                          child: Text(
                            _amount(c.display['amount']!, c.display['currency']),
                            style: context.text.displaySmall?.copyWith(
                              color: Colors.white,
                              fontFeatures: const [FontFeature.tabularFigures()],
                            ),
                          ),
                        ),
                      ],
                      const SizedBox(height: 10),
                      Ticker(
                        builder: (context) {
                          final left = c.expiresAt.difference(DateTime.now());
                          return Text(
                            left.isNegative ? t.expired : t.expiresIn(formatLeft(left)),
                            style: context.text.bodyMedium?.copyWith(color: Motabiq.sky),
                          );
                        },
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 16),
                if (c.display.keys.any((k) => k != 'amount' && k != 'currency'))
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
                      child: Column(
                        children: [
                          for (final e in c.display.entries.where((e) => e.key != 'amount' && e.key != 'currency'))
                            Padding(
                              padding: const EdgeInsets.symmetric(vertical: 10),
                              child: Row(
                                children: [
                                  Text(displayLabel(t, e.key), style: context.text.bodyMedium),
                                  const SizedBox(width: 16),
                                  Expanded(
                                    // Masked Latin values ("Ahmed S***", "****4521") keep their own direction in Arabic.
                                    child: Text(
                                      e.value,
                                      textAlign: TextAlign.end,
                                      textDirection: Bidi.detectRtlDirectionality(e.value)
                                          ? TextDirection.rtl
                                          : TextDirection.ltr,
                                      style: context.text.titleSmall,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                        ],
                      ),
                    ),
                  ),
                const SizedBox(height: 16),
                Text(t.stepsLabel, style: context.text.titleSmall),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final s in c.steps)
                      StatusPill(
                        stepLabel(t, s.method),
                        color: switch (s.status) {
                          'APPROVED' => context.tones.success,
                          'PENDING' => context.colors.primary,
                          _ => context.tones.dim,
                        },
                        icon: switch (s.status) {
                          'APPROVED' => Icons.check_circle_rounded,
                          'PENDING' => Icons.radio_button_checked_rounded,
                          _ => Icons.radio_button_unchecked_rounded,
                        },
                      ),
                  ],
                ),
                if (c.currentMethod == 'BIOMETRIC' && c.steps.length > 1) ...[
                  const SizedBox(height: 14),
                  Text(t.nextStepFingerprint, style: context.text.bodyMedium),
                ],
                if (c.currentMethod == 'OTP') ...[
                  const SizedBox(height: 14),
                  Text(t.otpStepBody(c.providerName), style: context.text.bodyLarge),
                ],
                if (_error != null) ...[
                  const SizedBox(height: 16),
                  StatusPill(_error!, color: context.tones.danger, icon: Icons.error_outline_rounded),
                ],
                if (_busy) ...[const SizedBox(height: 20), const Center(child: CircularProgressIndicator())],
              ],
            ),
    );
  }

  List<Widget> _actions(L10n t, ChallengeView c) => switch (c.currentMethod) {
    'OTP' => [FilledButton(onPressed: () => context.go('/home/codes'), child: Text(t.openCodes))],
    'BIOMETRIC' => [
      FilledButton.icon(
        onPressed: _busy ? null : () => _decide(true),
        icon: const Icon(Icons.fingerprint_rounded),
        label: Text(t.approveWithFingerprint),
      ),
      OutlinedButton(onPressed: _busy ? null : () => _decide(false), child: Text(t.decline)),
    ],
    'PUSH' => [
      FilledButton(onPressed: _busy ? null : () => _decide(true), child: Text(t.approve)),
      OutlinedButton(onPressed: _busy ? null : () => _decide(false), child: Text(t.decline)),
    ],
    _ => [FilledButton(onPressed: () => context.pop(), child: Text(t.close))],
  };

  /// 250000 YER → "250,000 YER".
  static String _amount(String amount, String? currency) {
    final n = num.tryParse(amount);
    final text = n == null
        ? amount
        : n
              .toStringAsFixed(n == n.roundToDouble() ? 0 : 2)
              .replaceAllMapped(RegExp(r'\B(?=(\d{3})+(?!\d))'), (_) => ',');
    return currency == null ? text : '$text $currency';
  }
}
