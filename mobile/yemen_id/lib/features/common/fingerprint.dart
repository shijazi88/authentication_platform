import 'package:flutter/material.dart';

import '../../core/api/cid_api.dart';
import '../../core/sdk/identity_sdk.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

/// Asks the SDK for one finger. With the demo SDK, the tester picks the outcome.
Future<FingerprintCapture?> captureFingerprint(BuildContext context, IdentitySdk sdk) async {
  if (!sdk.isDemo) return sdk.captureFingerprint();
  final t = L10n.of(context);
  final match = await showModalBottomSheet<bool>(
    context: context,
    builder: (context) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(24, 0, 24, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const Center(child: IconTile(Icons.fingerprint_rounded, size: 64)),
            const SizedBox(height: 16),
            Text(t.fpCapture, textAlign: TextAlign.center, style: context.text.titleLarge),
            const SizedBox(height: 8),
            Row(
              mainAxisAlignment: MainAxisAlignment.center,
              children: [
                const DemoBadge(),
                const SizedBox(width: 8),
                Flexible(
                  child: Text(t.demoNote, style: context.text.bodySmall?.copyWith(color: context.tones.muted)),
                ),
              ],
            ),
            const SizedBox(height: 20),
            FilledButton(onPressed: () => Navigator.pop(context, true), child: Text(t.demoMatching)),
            const SizedBox(height: 10),
            OutlinedButton(onPressed: () => Navigator.pop(context, false), child: Text(t.demoOther)),
          ],
        ),
      ),
    ),
  );
  if (match == null) return null;
  return sdk.captureFingerprint(simulateMatch: match);
}
