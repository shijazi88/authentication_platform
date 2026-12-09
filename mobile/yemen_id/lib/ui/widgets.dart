import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_svg/flutter_svg.dart';

import '../core/theme/motabiq.dart';
import '../l10n/gen/app_localizations.dart';

/// The MOTABIQ mark (single color).
class BrandMark extends StatelessWidget {
  const BrandMark({super.key, this.size = 40, this.color});

  final double size;
  final Color? color;

  @override
  Widget build(BuildContext context) => SvgPicture.asset(
    'assets/brand/motabiq-mark.svg',
    width: size,
    height: size,
    colorFilter: ColorFilter.mode(color ?? context.colors.primary, BlendMode.srcIn),
  );
}

/// The navy → azure panel used for heroes and headers, with the mark as a watermark.
class GradientPanel extends StatelessWidget {
  const GradientPanel({super.key, required this.child, this.padding = const EdgeInsets.all(24), this.radius = 24});

  final Widget child;
  final EdgeInsetsGeometry padding;
  final double radius;

  @override
  Widget build(BuildContext context) => ClipRRect(
    borderRadius: BorderRadius.circular(radius),
    child: DecoratedBox(
      decoration: const BoxDecoration(gradient: Motabiq.gradient),
      child: Stack(
        children: [
          const PositionedDirectional(
            end: -28,
            bottom: -36,
            child: Opacity(opacity: 0.10, child: BrandMark(size: 150, color: Colors.white)),
          ),
          Padding(padding: padding, child: child),
        ],
      ),
    ),
  );
}

/// An icon on a soft tinted tile.
class IconTile extends StatelessWidget {
  const IconTile(this.icon, {super.key, this.size = 48, this.color, this.background});

  final IconData icon;
  final double size;
  final Color? color;
  final Color? background;

  @override
  Widget build(BuildContext context) => Container(
    width: size,
    height: size,
    decoration: BoxDecoration(
      color: background ?? context.tones.accentSoft,
      borderRadius: BorderRadius.circular(size * 0.3),
    ),
    child: Icon(icon, size: size * 0.5, color: color ?? context.colors.primary),
  );
}

/// A big round illustration for flow steps (document, fingerprint, key); pulses while [busy].
class StepIllustration extends StatefulWidget {
  const StepIllustration({super.key, required this.icon, this.busy = false, this.success = false});

  final IconData icon;
  final bool busy;
  final bool success;

  @override
  State<StepIllustration> createState() => _StepIllustrationState();
}

class _StepIllustrationState extends State<StepIllustration> with SingleTickerProviderStateMixin {
  late final AnimationController _pulse = AnimationController(
    vsync: this,
    duration: const Duration(milliseconds: 1400),
  );

  @override
  void initState() {
    super.initState();
    if (widget.busy) _pulse.repeat(reverse: true);
  }

  @override
  void didUpdateWidget(StepIllustration old) {
    super.didUpdateWidget(old);
    if (widget.busy && !_pulse.isAnimating) _pulse.repeat(reverse: true);
    if (!widget.busy && _pulse.isAnimating) _pulse.animateTo(0);
  }

  @override
  void dispose() {
    _pulse.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final ok = widget.success;
    return AnimatedBuilder(
      animation: _pulse,
      builder: (context, _) => Container(
        width: 168,
        height: 168,
        alignment: Alignment.center,
        decoration: BoxDecoration(
          shape: BoxShape.circle,
          color: (ok ? context.tones.success : context.colors.secondary).withValues(alpha: 0.08 + 0.08 * _pulse.value),
        ),
        child: Container(
          width: 116,
          height: 116,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            gradient: ok ? null : Motabiq.gradient,
            color: ok ? context.tones.success : null,
            boxShadow: [
              BoxShadow(
                color: (ok ? context.tones.success : Motabiq.azure).withValues(alpha: 0.35),
                blurRadius: 30,
                offset: const Offset(0, 12),
              ),
            ],
          ),
          child: Icon(ok ? Icons.check_rounded : widget.icon, size: 54, color: Colors.white),
        ),
      ),
    );
  }
}

class DemoBadge extends StatelessWidget {
  const DemoBadge({super.key});

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
    decoration: BoxDecoration(
      color: Motabiq.amber.withValues(alpha: 0.15),
      borderRadius: BorderRadius.circular(99),
      border: Border.all(color: Motabiq.amber.withValues(alpha: 0.4)),
    ),
    child: Text(
      L10n.of(context).demoBadge,
      style: context.text.labelSmall?.copyWith(color: context.tones.warning, fontWeight: FontWeight.w700),
    ),
  );
}

class StatusPill extends StatelessWidget {
  const StatusPill(this.label, {super.key, required this.color, this.icon});

  final String label;
  final Color color;
  final IconData? icon;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
    decoration: BoxDecoration(color: color.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(99)),
    child: Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (icon != null) ...[Icon(icon, size: 14, color: color), const SizedBox(width: 4)],
        Text(
          label,
          style: context.text.labelMedium?.copyWith(color: color, fontWeight: FontWeight.w600),
        ),
      ],
    ),
  );
}

/// A screen with content on top and actions pinned to the bottom.
class FlowLayout extends StatelessWidget {
  const FlowLayout({super.key, required this.children, this.actions = const [], this.header});

  final Widget? header;
  final List<Widget> children;
  final List<Widget> actions;

  @override
  Widget build(BuildContext context) => SafeArea(
    child: Column(
      children: [
        ?header,
        Expanded(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 8, 24, 24),
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: children),
          ),
        ),
        if (actions.isNotEmpty)
          Padding(
            padding: const EdgeInsets.fromLTRB(24, 8, 24, 16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (var i = 0; i < actions.length; i++) ...[if (i > 0) const SizedBox(height: 10), actions[i]],
              ],
            ),
          ),
      ],
    ),
  );
}

/// "Step 2 of 4" with a thin progress bar.
class StepProgress extends StatelessWidget {
  const StepProgress({super.key, required this.step, required this.total});

  final int step;
  final int total;

  @override
  Widget build(BuildContext context) => Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    children: [
      Text(
        L10n.of(context).stepOf(step, total),
        style: context.text.labelLarge?.copyWith(color: context.colors.secondary),
      ),
      const SizedBox(height: 8),
      Row(
        children: [
          for (var i = 1; i <= total; i++) ...[
            Expanded(
              child: AnimatedContainer(
                duration: const Duration(milliseconds: 300),
                height: 4,
                decoration: BoxDecoration(
                  color: i <= step ? context.colors.primary : context.tones.border,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
            ),
            if (i < total) const SizedBox(width: 6),
          ],
        ],
      ),
    ],
  );
}

class EmptyState extends StatelessWidget {
  const EmptyState({super.key, required this.icon, required this.title, required this.body, this.action});

  final IconData icon;
  final String title;
  final String body;
  final Widget? action;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(horizontal: 32, vertical: 40),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        IconTile(icon, size: 72),
        const SizedBox(height: 20),
        Text(title, textAlign: TextAlign.center, style: context.text.titleLarge),
        const SizedBox(height: 8),
        Text(body, textAlign: TextAlign.center, style: context.text.bodyMedium),
        if (action != null) ...[const SizedBox(height: 24), action!],
      ],
    ),
  );
}

enum ResultKind { success, declined, failed, waiting }

/// The end of a decision: big icon, title, one line, one button.
class ResultView extends StatelessWidget {
  const ResultView({super.key, required this.kind, required this.title, required this.body, required this.action});

  final ResultKind kind;
  final String title;
  final String body;
  final Widget action;

  @override
  Widget build(BuildContext context) {
    final (icon, color) = switch (kind) {
      ResultKind.success => (Icons.check_rounded, context.tones.success),
      ResultKind.declined => (Icons.block_rounded, context.tones.muted),
      ResultKind.failed => (Icons.error_outline_rounded, context.tones.danger),
      ResultKind.waiting => (Icons.hourglass_top_rounded, context.tones.warning),
    };
    return FlowLayout(
      actions: [action],
      children: [
        const SizedBox(height: 48),
        Center(
          child: Container(
            width: 112,
            height: 112,
            decoration: BoxDecoration(color: color.withValues(alpha: 0.12), shape: BoxShape.circle),
            child: Icon(icon, size: 56, color: color),
          ),
        ),
        const SizedBox(height: 28),
        Text(title, textAlign: TextAlign.center, style: context.text.headlineSmall),
        const SizedBox(height: 10),
        Text(
          body,
          textAlign: TextAlign.center,
          style: context.text.bodyLarge?.copyWith(color: context.tones.muted),
        ),
      ],
    );
  }
}

/// Six dots for a PIN being typed.
class PinDots extends StatelessWidget {
  const PinDots({super.key, required this.filled, this.length = 6, this.error = false});

  final int filled;
  final int length;
  final bool error;

  @override
  Widget build(BuildContext context) => Row(
    mainAxisAlignment: MainAxisAlignment.center,
    children: [
      for (var i = 0; i < length; i++)
        AnimatedContainer(
          duration: const Duration(milliseconds: 150),
          margin: const EdgeInsets.symmetric(horizontal: 8),
          width: 14,
          height: 14,
          decoration: BoxDecoration(
            shape: BoxShape.circle,
            color: error
                ? context.tones.danger
                : i < filled
                ? context.colors.primary
                : Colors.transparent,
            border: Border.all(color: error ? context.tones.danger : context.colors.primary, width: 1.6),
          ),
        ),
    ],
  );
}

/// A phone-style keypad. Digits stay left-to-right in both languages.
class PinPad extends StatelessWidget {
  const PinPad({super.key, required this.onDigit, required this.onDelete, this.onBiometric});

  final ValueChanged<String> onDigit;
  final VoidCallback onDelete;
  final VoidCallback? onBiometric;

  @override
  Widget build(BuildContext context) {
    Widget key(Widget child, VoidCallback? onTap) => Expanded(
      child: Padding(
        padding: const EdgeInsets.all(6),
        child: AspectRatio(
          aspectRatio: 1.6,
          child: Material(
            color: onTap == null ? Colors.transparent : context.colors.surface,
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(18),
              side: onTap == null ? BorderSide.none : BorderSide(color: context.tones.border),
            ),
            child: InkWell(
              borderRadius: BorderRadius.circular(18),
              onTap: onTap == null
                  ? null
                  : () {
                      HapticFeedback.selectionClick();
                      onTap();
                    },
              child: Center(child: child),
            ),
          ),
        ),
      ),
    );
    Widget digit(String d) => key(Text(d, style: context.text.headlineSmall), () => onDigit(d));
    return Directionality(
      textDirection: TextDirection.ltr,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          for (final row in const [
            ['1', '2', '3'],
            ['4', '5', '6'],
            ['7', '8', '9'],
          ])
            Row(children: [for (final d in row) digit(d)]),
          Row(
            children: [
              key(
                onBiometric == null
                    ? const SizedBox()
                    : Icon(Icons.fingerprint_rounded, size: 30, color: context.colors.primary),
                onBiometric,
              ),
              digit('0'),
              key(Icon(Icons.backspace_outlined, color: context.tones.muted), onDelete),
            ],
          ),
        ],
      ),
    );
  }
}

/// Rebuilds every second: for expiry countdowns and code timers.
class Ticker extends StatefulWidget {
  const Ticker({super.key, required this.builder});

  final WidgetBuilder builder;

  @override
  State<Ticker> createState() => _TickerState();
}

class _TickerState extends State<Ticker> {
  late final Timer _timer = Timer.periodic(const Duration(seconds: 1), (_) => setState(() {}));

  @override
  void dispose() {
    _timer.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.builder(context);
}

/// "4:52" — minutes and seconds left.
String formatLeft(Duration d) {
  if (d.isNegative) return '0:00';
  final m = d.inMinutes;
  final s = d.inSeconds % 60;
  return '$m:${s.toString().padLeft(2, '0')}';
}

void showMessage(BuildContext context, String message, {bool error = false}) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(message), backgroundColor: error ? context.tones.danger : null));
}
