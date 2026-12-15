import 'package:flutter/material.dart';
import '../api.dart';
import '../i18n.dart';
import '../theme.dart';
import 'orders.dart';

class GameScreen extends StatefulWidget {
  final Map<String, dynamic> game;
  const GameScreen({super.key, required this.game});
  @override
  State<GameScreen> createState() => _GameScreenState();
}

class _GameScreenState extends State<GameScreen> {
  bool loading = true;
  bool busy = false;
  String? error;
  List<dynamic> packages = [];
  List<dynamic> methods = [];
  Map<String, dynamic>? pkg;
  Map<String, dynamic>? method;
  final playerId = TextEditingController();

  @override
  void initState() {
    super.initState();
    playerId.addListener(() => setState(() {}));
    load();
  }

  @override
  void dispose() {
    playerId.dispose();
    super.dispose();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      final r = await Future.wait([
        Api.get('/games/${widget.game['id']}/packages'),
        Api.get('/payment-methods'),
      ]);
      packages = List<dynamic>.from(r[0] as List);
      methods = List<dynamic>.from(r[1] as List);
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  Future<void> confirm() async {
    setState(() => busy = true);
    try {
      final o = await Api.post('/orders', {
        'package_id': pkg!['id'],
        'player_id': playerId.text.trim(),
        'payment_method_id': method!['id'],
      });
      if (!mounted) return;
      toast(context, L.t('order_created'));
      Navigator.of(context).pushReplacement(
        MaterialPageRoute(builder: (_) => OrderDetailScreen(orderId: o['id'] as int)),
      );
    } on ApiException catch (e) {
      if (mounted) {
        toast(context, L.err(e.code));
        setState(() => busy = false);
      }
    }
  }

  Widget choice({required bool selected, required VoidCallback onTap, required Widget child}) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Panel(onTap: onTap, borderColor: selected ? kBlue : kLine, child: child),
    );
  }

  Widget title(String t) => Padding(
        padding: const EdgeInsets.fromLTRB(0, 18, 0, 8),
        child: Text(t, style: const TextStyle(fontSize: 16, fontWeight: FontWeight.bold)),
      );

  @override
  Widget build(BuildContext context) {
    final g = widget.game;
    final idLabel = (g['id_label'] ?? 'Player ID').toString();
    final ready = pkg != null && method != null && playerId.text.trim().length >= 3;

    Widget body;
    if (loading) {
      body = const Center(child: CircularProgressIndicator());
    } else if (error != null) {
      body = ErrorBox(message: error!, onRetry: load, retryLabel: L.t('retry'));
    } else {
      body = ListView(padding: const EdgeInsets.all(16), children: [
        title(L.t('packages')),
        if (packages.isEmpty) Text(L.t('no_data'), style: const TextStyle(color: kMuted)),
        ...packages.map((p) {
          final m = Map<String, dynamic>.from(p as Map);
          return choice(
            selected: pkg?['id'] == m['id'],
            onTap: () => setState(() => pkg = m),
            child: Row(children: [
              Expanded(child: Text(m['title'].toString(), style: const TextStyle(fontWeight: FontWeight.bold))),
              Column(crossAxisAlignment: CrossAxisAlignment.end, children: [
                Text(dzd(m['price_dzd']), style: const TextStyle(color: kBlue, fontWeight: FontWeight.bold)),
                if (m['old_price_dzd'] != null)
                  Text(dzd(m['old_price_dzd']), style: const TextStyle(color: kMuted, fontSize: 12, decoration: TextDecoration.lineThrough)),
              ]),
            ]),
          );
        }),
        title(idLabel),
        TextField(controller: playerId, decoration: InputDecoration(hintText: L.t('player_id'))),
        title(L.t('payment_method')),
        if (methods.isEmpty) Text(L.t('no_data'), style: const TextStyle(color: kMuted)),
        ...methods.map((p) {
          final m = Map<String, dynamic>.from(p as Map);
          return choice(
            selected: method?['id'] == m['id'],
            onTap: () => setState(() => method = m),
            child: Row(children: [
              const Icon(Icons.account_balance_wallet, color: kViolet),
              const SizedBox(width: 10),
              Expanded(child: Text(m['name'].toString())),
            ]),
          );
        }),
        title(L.t('summary')),
        Panel(
          child: Column(children: [
            _row(L.t('game'), g['name'].toString()),
            _row(L.t('package'), pkg?['title']?.toString() ?? '-'),
            _row(idLabel, playerId.text.trim().isEmpty ? '-' : playerId.text.trim()),
            _row(L.t('payment_method'), method?['name']?.toString() ?? '-'),
            const Divider(color: kLine),
            _row(L.t('total'), pkg == null ? '-' : dzd(pkg!['price_dzd']), bold: true),
          ]),
        ),
        const SizedBox(height: 16),
        NeonButton(label: L.t('confirm'), busy: busy, onPressed: ready ? confirm : null),
        const SizedBox(height: 24),
      ]);
    }

    return Scaffold(
      appBar: AppBar(title: Text(g['name'].toString())),
      body: body,
    );
  }

  Widget _row(String k, String v, {bool bold = false}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(children: [
          Text(k, style: const TextStyle(color: kMuted)),
          const SizedBox(width: 12),
          Expanded(
            child: Text(v, textAlign: TextAlign.end, style: TextStyle(fontWeight: bold ? FontWeight.bold : FontWeight.normal, fontSize: bold ? 17 : 14)),
          ),
        ]),
      );
}
