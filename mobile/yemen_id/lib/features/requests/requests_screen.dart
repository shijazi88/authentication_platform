import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/api/cid_api.dart';
import '../../core/errors.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';
import '../common/labels.dart';

/// Pending consents and confirmations. Polled while open (push arrives once the accounts exist).
class RequestsScreen extends ConsumerStatefulWidget {
  const RequestsScreen({super.key});

  @override
  ConsumerState<RequestsScreen> createState() => _RequestsScreenState();
}

class _RequestsScreenState extends ConsumerState<RequestsScreen> {
  Inbox? _inbox;
  Object? _error;
  Timer? _poll;
  late final AppLifecycleListener _lifecycle = AppLifecycleListener(onResume: _refresh);

  @override
  void initState() {
    super.initState();
    _lifecycle;
    _refresh();
    _poll = Timer.periodic(const Duration(seconds: 10), (_) => _refresh());
  }

  @override
  void dispose() {
    _poll?.cancel();
    _lifecycle.dispose();
    super.dispose();
  }

  Future<void> _refresh() async {
    try {
      final inbox = await ref.read(cidApiProvider).inbox();
      if (mounted) setState(() => (_inbox = inbox, _error = null));
    } catch (e) {
      if (mounted) setState(() => _error = e);
    }
  }

  Future<void> _open(String location) async {
    await context.push(location);
    _refresh();
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final inbox = _inbox;
    final items = <Widget>[
      if (inbox != null) ...[
        for (final c in inbox.consents)
          _RequestCard(
            icon: Icons.how_to_reg_outlined,
            kind: t.consentRequest,
            provider: c.providerName,
            title: purposeLabel(t, c.purpose),
            expiresAt: c.expiresAt,
            onTap: () => _open('/consent/${c.id}'),
          ),
        for (final c in inbox.challenges)
          _RequestCard(
            icon: actionIcon(c.actionType),
            kind: t.confirmRequest,
            provider: c.providerName,
            title: actionLabel(t, c.actionType),
            expiresAt: c.expiresAt,
            onTap: () => _open('/challenge/${c.id}'),
          ),
      ],
    ];
    return Scaffold(
      appBar: AppBar(
        title: Text(t.requestsTitle),
        actions: const [Padding(padding: EdgeInsetsDirectional.only(end: 16), child: BrandMark(size: 26))],
      ),
      body: RefreshIndicator(
        onRefresh: _refresh,
        child: inbox == null && _error == null
            ? const Center(child: CircularProgressIndicator())
            : ListView(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 24),
                children: [
                  if (_error != null)
                    Padding(
                      padding: const EdgeInsets.only(bottom: 12),
                      child: StatusPill(
                        errorText(t, _error!),
                        color: context.tones.danger,
                        icon: Icons.cloud_off_rounded,
                      ),
                    ),
                  if (items.isEmpty && inbox != null)
                    EmptyState(icon: Icons.inbox_outlined, title: t.requestsEmptyTitle, body: t.requestsEmptyBody)
                  else
                    for (final w in items) Padding(padding: const EdgeInsets.only(bottom: 12), child: w),
                ],
              ),
      ),
    );
  }
}

class _RequestCard extends StatelessWidget {
  const _RequestCard({
    required this.icon,
    required this.kind,
    required this.provider,
    required this.title,
    required this.expiresAt,
    required this.onTap,
  });

  final IconData icon;
  final String kind;
  final String provider;
  final String title;
  final DateTime expiresAt;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              Container(
                width: 50,
                height: 50,
                decoration: BoxDecoration(gradient: Motabiq.gradient, borderRadius: BorderRadius.circular(15)),
                child: Icon(icon, color: Colors.white, size: 24),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      kind.toUpperCase(),
                      style: context.text.labelSmall?.copyWith(color: context.colors.secondary, letterSpacing: 0.6),
                    ),
                    const SizedBox(height: 2),
                    Text(title, style: context.text.titleMedium),
                    Text(provider, style: context.text.bodyMedium),
                  ],
                ),
              ),
              const SizedBox(width: 8),
              Column(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Ticker(
                    builder: (context) {
                      final left = expiresAt.difference(DateTime.now());
                      return StatusPill(
                        left.isNegative ? t.expired : formatLeft(left),
                        color: left.inSeconds < 60 ? context.tones.warning : context.colors.primary,
                        icon: Icons.schedule_rounded,
                      );
                    },
                  ),
                  const SizedBox(height: 10),
                  Icon(
                    Directionality.of(context) == TextDirection.rtl ? Icons.chevron_left : Icons.chevron_right,
                    color: context.tones.dim,
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
