import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/crypto/totp.dart';
import '../../core/storage/vault.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

/// The built-in authenticator: one rotating code per service provider (spec §4.3).
class CodesScreen extends ConsumerStatefulWidget {
  const CodesScreen({super.key});

  @override
  ConsumerState<CodesScreen> createState() => _CodesScreenState();
}

class _CodesScreenState extends ConsumerState<CodesScreen> {
  List<Authenticator>? _items;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final items = await ref.read(vaultProvider).authenticators();
    if (mounted) setState(() => _items = items..sort((a, b) => a.providerName.compareTo(b.providerName)));
  }

  Future<void> _add() async {
    await context.push('/codes/add');
    _load();
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final items = _items;
    return Scaffold(
      appBar: AppBar(
        title: Text(t.codesTitle),
        actions: [
          if (items?.isNotEmpty ?? false)
            IconButton(onPressed: _add, icon: const Icon(Icons.qr_code_scanner_rounded), tooltip: t.addCode),
          const SizedBox(width: 8),
        ],
      ),
      body: items == null
          ? const Center(child: CircularProgressIndicator())
          : items.isEmpty
          ? Center(
              child: EmptyState(
                icon: Icons.pin_outlined,
                title: t.codesEmptyTitle,
                body: t.codesEmptyBody,
                action: FilledButton.icon(
                  onPressed: _add,
                  icon: const Icon(Icons.qr_code_scanner_rounded),
                  label: Text(t.addCode),
                ),
              ),
            )
          : Ticker(
              builder: (context) {
                final now = ref.read(apiClientProvider).clock.now();
                return ListView.separated(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
                  itemCount: items.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 12),
                  itemBuilder: (context, i) => _CodeCard(a: items[i], now: now),
                );
              },
            ),
    );
  }
}

class _CodeCard extends StatelessWidget {
  const _CodeCard({required this.a, required this.now});

  final Authenticator a;
  final DateTime now;

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final code = Totp.code(
      Totp.base32Decode(a.secret),
      now,
      digits: a.digits,
      period: a.period,
      algorithm: a.algorithm,
    );
    final left = Totp.secondsLeft(now, period: a.period);
    final grouped = code.length == 6 ? '${code.substring(0, 3)} ${code.substring(3)}' : code;
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () {
          Clipboard.setData(ClipboardData(text: code));
          showMessage(context, t.copied);
        },
        child: Padding(
          padding: const EdgeInsets.fromLTRB(18, 16, 18, 16),
          child: Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(a.providerName, style: context.text.titleSmall),
                    const SizedBox(height: 6),
                    Directionality(
                      textDirection: TextDirection.ltr,
                      child: Text(
                        grouped,
                        style: context.text.displaySmall?.copyWith(
                          fontFamily: 'Inter',
                          color: left <= 5 ? context.tones.warning : context.colors.primary,
                          letterSpacing: 2,
                          fontFeatures: const [FontFeature.tabularFigures()],
                        ),
                      ),
                    ),
                    Text(t.newCodeIn(left), style: context.text.bodySmall?.copyWith(color: context.tones.dim)),
                  ],
                ),
              ),
              SizedBox(
                width: 44,
                height: 44,
                child: Stack(
                  alignment: Alignment.center,
                  children: [
                    CircularProgressIndicator(
                      value: left / a.period,
                      strokeWidth: 4,
                      backgroundColor: context.tones.border,
                      color: left <= 5 ? context.tones.warning : Motabiq.azure,
                    ),
                    Text('$left', style: context.text.labelMedium),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
