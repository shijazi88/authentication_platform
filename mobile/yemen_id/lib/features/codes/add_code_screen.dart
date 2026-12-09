import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../../app/providers.dart';
import '../../core/crypto/jose.dart';
import '../../core/errors.dart';
import '../../core/storage/vault.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

/// Scans the provider's QR (`yemenid://bind?t=…&p=…`), claims the authenticator and
/// keeps its secret — which arrives encrypted to this phone's key.
class AddCodeScreen extends ConsumerStatefulWidget {
  const AddCodeScreen({super.key});

  @override
  ConsumerState<AddCodeScreen> createState() => _AddCodeScreenState();
}

class _AddCodeScreenState extends ConsumerState<AddCodeScreen> {
  final _scanner = MobileScannerController(formats: const [BarcodeFormat.qrCode]);
  bool _busy = false;

  @override
  void dispose() {
    _scanner.dispose();
    super.dispose();
  }

  static String? tokenFrom(String raw) {
    final uri = Uri.tryParse(raw.trim());
    if (uri == null || uri.scheme != 'yemenid' || uri.host != 'bind') return null;
    final token = uri.queryParameters['t'];
    return token == null || token.isEmpty ? null : token;
  }

  Future<void> _claim(String raw) async {
    if (_busy) return;
    final t = L10n.of(context);
    final token = tokenFrom(raw);
    if (token == null) {
      showMessage(context, t.invalidQr, error: true);
      return;
    }
    setState(() => _busy = true);
    await _scanner.stop();
    try {
      final issued = await ref.read(cidApiProvider).claimAuthenticator(token);
      final opened = await Jose.decryptToDevice(issued.encryptedSecret, ref.read(deviceKeysProvider).agree);
      await ref
          .read(vaultProvider)
          .putAuthenticator(
            Authenticator(
              bindingId: issued.bindingId,
              providerName: issued.providerName,
              secret: opened['secret'] as String,
              algorithm: issued.algorithm,
              digits: issued.digits,
              period: issued.period,
              addedAt: DateTime.now(),
            ),
          );
      if (!mounted) return;
      showMessage(context, t.authenticatorAdded(issued.providerName));
      context.pop();
    } catch (e) {
      if (!mounted) return;
      showMessage(context, errorText(t, e), error: true);
      setState(() => _busy = false);
      await _scanner.start();
    }
  }

  Future<void> _enterManually() async {
    final t = L10n.of(context);
    final controller = TextEditingController();
    final value = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(t.pasteLink),
        content: Directionality(
          textDirection: TextDirection.ltr,
          child: TextField(
            controller: controller,
            autofocus: true,
            decoration: InputDecoration(hintText: t.pasteHint),
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: Text(t.cancel)),
          TextButton(onPressed: () => Navigator.pop(context, controller.text), child: Text(t.continueLabel)),
        ],
      ),
    );
    if (value != null && value.isNotEmpty) await _claim(value);
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    return Scaffold(
      backgroundColor: Motabiq.deep,
      appBar: AppBar(
        backgroundColor: Motabiq.deep,
        foregroundColor: Colors.white,
        systemOverlayStyle: Motabiq.overlayOnDark,
        title: Text(t.scanTitle, style: context.text.titleLarge?.copyWith(color: Colors.white)),
      ),
      body: SafeArea(
        child: Column(
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(24, 0, 24, 20),
              child: Text(
                t.scanBody,
                style: context.text.bodyLarge?.copyWith(color: Colors.white.withValues(alpha: 0.75)),
              ),
            ),
            Expanded(
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 24),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(28),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      MobileScanner(
                        controller: _scanner,
                        onDetect: (capture) {
                          final raw = capture.barcodes.firstOrNull?.rawValue;
                          if (raw != null) _claim(raw);
                        },
                        errorBuilder: (context, error) => ColoredBox(
                          color: Motabiq.navy,
                          child: Center(
                            child: Icon(
                              Icons.no_photography_outlined,
                              size: 48,
                              color: Colors.white.withValues(alpha: 0.6),
                            ),
                          ),
                        ),
                      ),
                      IgnorePointer(
                        child: Center(
                          child: Container(
                            width: 230,
                            height: 230,
                            decoration: BoxDecoration(
                              borderRadius: BorderRadius.circular(24),
                              border: Border.all(color: Motabiq.sky, width: 3),
                            ),
                          ),
                        ),
                      ),
                      if (_busy)
                        const ColoredBox(
                          color: Color(0x88000000),
                          child: Center(child: CircularProgressIndicator()),
                        ),
                    ],
                  ),
                ),
              ),
            ),
            Padding(
              padding: const EdgeInsets.all(16),
              child: TextButton.icon(
                style: TextButton.styleFrom(foregroundColor: Colors.white),
                onPressed: _busy ? null : _enterManually,
                icon: const Icon(Icons.keyboard_rounded),
                label: Text(t.pasteLink),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
