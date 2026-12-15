import 'package:flutter/material.dart';

const Color kBg = Color(0xFF07070D);
const Color kPanel = Color(0xFF101019);
const Color kPanel2 = Color(0xFF171726);
const Color kLine = Color(0xFF26263A);
const Color kMuted = Color(0xFF8B8AA8);
const Color kBlue = Color(0xFF1FB6FF);
const Color kViolet = Color(0xFF8B5CF6);

ThemeData buildTheme() {
  final border = OutlineInputBorder(
    borderRadius: BorderRadius.circular(12),
    borderSide: const BorderSide(color: kLine),
  );
  return ThemeData(
    brightness: Brightness.dark,
    useMaterial3: true,
    scaffoldBackgroundColor: kBg,
    colorScheme: const ColorScheme.dark(primary: kBlue, secondary: kViolet, surface: kPanel),
    appBarTheme: const AppBarTheme(backgroundColor: kBg, elevation: 0, centerTitle: true),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: kPanel2,
      border: border,
      enabledBorder: border,
      focusedBorder: border.copyWith(borderSide: const BorderSide(color: kBlue)),
    ),
  );
}

String dzd(dynamic v) => '${(double.tryParse(v.toString()) ?? 0).toStringAsFixed(0)} DZD';

Color statusColor(String s) {
  switch (s) {
    case 'completed':
      return const Color(0xFF22C55E);
    case 'rejected':
    case 'cancelled':
      return const Color(0xFFEF4444);
    case 'pending_payment':
      return const Color(0xFFF59E0B);
    case 'payment_review':
      return kBlue;
    default:
      return kViolet;
  }
}

class Panel extends StatelessWidget {
  final Widget child;
  final VoidCallback? onTap;
  final EdgeInsets padding;
  final Color? borderColor;
  const Panel({super.key, required this.child, this.onTap, this.padding = const EdgeInsets.all(14), this.borderColor});

  @override
  Widget build(BuildContext context) {
    final r = BorderRadius.circular(16);
    return Material(
      color: kPanel,
      borderRadius: r,
      child: InkWell(
        borderRadius: r,
        onTap: onTap,
        child: Container(
          padding: padding,
          decoration: BoxDecoration(borderRadius: r, border: Border.all(color: borderColor ?? kLine)),
          child: child,
        ),
      ),
    );
  }
}

class NeonButton extends StatelessWidget {
  final String label;
  final VoidCallback? onPressed;
  final bool busy;
  const NeonButton({super.key, required this.label, this.onPressed, this.busy = false});

  @override
  Widget build(BuildContext context) {
    final enabled = onPressed != null && !busy;
    return Opacity(
      opacity: enabled ? 1 : 0.5,
      child: Container(
        height: 50,
        decoration: BoxDecoration(
          gradient: const LinearGradient(colors: [kBlue, kViolet]),
          borderRadius: BorderRadius.circular(14),
          boxShadow: [BoxShadow(color: kBlue.withOpacity(0.35), blurRadius: 16)],
        ),
        child: Material(
          color: Colors.transparent,
          child: InkWell(
            borderRadius: BorderRadius.circular(14),
            onTap: enabled ? onPressed : null,
            child: Center(
              child: busy
                  ? const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white))
                  : Text(label, style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16, color: Colors.white)),
            ),
          ),
        ),
      ),
    );
  }
}

class StatusChip extends StatelessWidget {
  final String status;
  final String label;
  const StatusChip({super.key, required this.status, required this.label});

  @override
  Widget build(BuildContext context) {
    final c = statusColor(status);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 3),
      decoration: BoxDecoration(borderRadius: BorderRadius.circular(99), border: Border.all(color: c)),
      child: Text(label, style: TextStyle(color: c, fontSize: 12)),
    );
  }
}

class LogoText extends StatelessWidget {
  final double size;
  const LogoText({super.key, this.size = 22});

  @override
  Widget build(BuildContext context) {
    return Text.rich(
      TextSpan(children: [
        TextSpan(text: 'GAME CHARGE ', style: TextStyle(fontSize: size, fontWeight: FontWeight.w800, shadows: [Shadow(color: kBlue.withOpacity(0.7), blurRadius: 14)])),
        TextSpan(text: 'PRO', style: TextStyle(fontSize: size, fontWeight: FontWeight.w800, color: kViolet, shadows: [Shadow(color: kViolet.withOpacity(0.8), blurRadius: 14)])),
      ]),
    );
  }
}

void toast(BuildContext context, String msg) {
  ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(msg)));
}

/// Shows an error with a retry button (used by list screens)
class ErrorBox extends StatelessWidget {
  final String message;
  final VoidCallback onRetry;
  final String retryLabel;
  const ErrorBox({super.key, required this.message, required this.onRetry, required this.retryLabel});

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Text(message, textAlign: TextAlign.center, style: const TextStyle(color: Color(0xFFEF4444))),
          const SizedBox(height: 12),
          OutlinedButton(onPressed: onRetry, child: Text(retryLabel)),
        ]),
      ),
    );
  }
}
