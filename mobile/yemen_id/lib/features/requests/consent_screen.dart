import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/api/cid_api.dart';
import '../../core/errors.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';
import '../common/fingerprint.dart';
import '../common/labels.dart';

/// A service provider asks for consent (spec §4.2): approve with a fingerprint, or decline.
class ConsentScreen extends ConsumerStatefulWidget {
  const ConsentScreen({super.key, required this.id});

  final String id;

  @override
  ConsumerState<ConsentScreen> createState() => _ConsentScreenState();
}

class _ConsentScreenState extends ConsumerState<ConsentScreen> {
  ConsentView? _consent;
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
      final c = await ref.read(cidApiProvider).consent(widget.id);
      if (mounted) setState(() => _consent = c);
    } catch (e) {
      if (mounted) setState(() => _loadError = e);
    }
  }

  Future<void> _decide(bool approve) async {
    final t = L10n.of(context);
    final c = _consent!;
    if (!approve) {
      final sure = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          title: Text(t.declineConfirmTitle),
          content: Text(t.declineConfirmBody(c.providerName)),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, false), child: Text(t.cancel)),
            TextButton(onPressed: () => Navigator.pop(context, true), child: Text(t.decline)),
          ],
        ),
      );
      if (sure != true) return;
    }
    setState(() => (_busy = true, _error = null));
    try {
      FingerprintCapture? capture;
      if (approve) {
        if (!mounted) return;
        capture = await captureFingerprint(context, ref.read(identitySdkProvider));
        if (capture == null) {
          setState(() => _busy = false);
          return;
        }
      }
      final r = await ref.read(cidApiProvider).decideConsent(c, approve: approve, fingerprint: capture);
      if (!mounted) return;
      setState(() {
        _busy = false;
        switch (r.result) {
          case 'APPROVED':
            _result = (kind: ResultKind.success, title: t.approvedTitle, body: t.approvedConsentBody(c.providerName));
          case 'REJECTED':
            _result = (kind: ResultKind.declined, title: t.declinedTitle, body: t.declinedBody);
          case 'NO_MATCH':
            _error = '${t.fpNoMatch}\n${t.attemptsLeft(r.attemptsLeft)}';
          default:
            _result = (kind: ResultKind.failed, title: t.failedTitle, body: t.failedBody);
        }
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
    final c = _consent;
    return Scaffold(
      appBar: AppBar(title: Text(t.consentRequest)),
      body: c == null
          ? Center(
              child: _loadError == null
                  ? const CircularProgressIndicator()
                  : EmptyState(icon: Icons.inbox_outlined, title: errorText(t, _loadError!), body: ''),
            )
          : FlowLayout(
              actions: [
                FilledButton.icon(
                  onPressed: _busy ? null : () => _decide(true),
                  icon: const Icon(Icons.fingerprint_rounded),
                  label: Text(t.approveWithFingerprint),
                ),
                OutlinedButton(onPressed: _busy ? null : () => _decide(false), child: Text(t.decline)),
              ],
              children: [
                GradientPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      _ProviderAvatar(name: c.providerName),
                      const SizedBox(height: 16),
                      Text(
                        t.consentAsks(c.providerName),
                        style: context.text.titleLarge?.copyWith(color: Colors.white),
                      ),
                      const SizedBox(height: 12),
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
                const SizedBox(height: 20),
                _Row(label: t.consentPurposeLabel, value: purposeLabel(t, c.purpose)),
                const SizedBox(height: 20),
                Text(t.consentWillShare, style: context.text.titleSmall),
                const SizedBox(height: 10),
                Card(
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 6),
                    child: Column(
                      children: [
                        for (final label in {
                          if (c.requestedFields.isEmpty) t.fieldIdentity,
                          for (final f in c.requestedFields) fieldLabel(t, f),
                        })
                          ListTile(
                            dense: true,
                            leading: Icon(Icons.check_circle_rounded, color: context.tones.success, size: 22),
                            title: Text(label, style: context.text.bodyLarge),
                          ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Icon(Icons.fingerprint_rounded, color: context.colors.secondary, size: 20),
                    const SizedBox(width: 8),
                    Expanded(child: Text(t.consentFingerprintNote, style: context.text.bodyMedium)),
                  ],
                ),
                if (_error != null) ...[
                  const SizedBox(height: 16),
                  StatusPill(_error!, color: context.tones.danger, icon: Icons.error_outline_rounded),
                ],
                if (_busy) ...[const SizedBox(height: 20), const Center(child: CircularProgressIndicator())],
              ],
            ),
    );
  }
}

class _ProviderAvatar extends StatelessWidget {
  const _ProviderAvatar({required this.name});

  final String name;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      Container(
        width: 44,
        height: 44,
        alignment: Alignment.center,
        decoration: BoxDecoration(color: Colors.white.withValues(alpha: 0.16), borderRadius: BorderRadius.circular(13)),
        child: Text(
          name.isEmpty ? '?' : name.characters.first.toUpperCase(),
          style: context.text.titleLarge?.copyWith(color: Colors.white),
        ),
      ),
      const SizedBox(width: 12),
      Expanded(
        child: Text(name, style: context.text.titleMedium?.copyWith(color: Colors.white.withValues(alpha: 0.9))),
      ),
    ],
  );
}

class _Row extends StatelessWidget {
  const _Row({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) => Row(
    children: [
      Text(label, style: context.text.bodyMedium),
      const Spacer(),
      Text(value, style: context.text.titleSmall),
    ],
  );
}
