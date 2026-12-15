import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import '../api.dart';
import '../i18n.dart';
import '../theme.dart';

class OrdersScreen extends StatefulWidget {
  const OrdersScreen({super.key});
  @override
  State<OrdersScreen> createState() => _OrdersScreenState();
}

class _OrdersScreenState extends State<OrdersScreen> {
  bool loading = true;
  String? error;
  List<dynamic> orders = [];

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      orders = List<dynamic>.from(await Api.get('/orders') as List);
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  @override
  Widget build(BuildContext context) {
    if (loading) return const Center(child: CircularProgressIndicator());
    if (error != null) return ErrorBox(message: error!, onRetry: load, retryLabel: L.t('retry'));
    return RefreshIndicator(
      onRefresh: load,
      child: orders.isEmpty
          ? ListView(children: [
              const SizedBox(height: 120),
              Center(child: Text(L.t('no_data'), style: const TextStyle(color: kMuted))),
            ])
          : ListView.separated(
              padding: const EdgeInsets.all(16),
              itemCount: orders.length,
              separatorBuilder: (_, __) => const SizedBox(height: 10),
              itemBuilder: (_, i) {
                final o = orders[i] as Map;
                return Panel(
                  onTap: () async {
                    await Navigator.of(context).push(MaterialPageRoute(builder: (_) => OrderDetailScreen(orderId: o['id'] as int)));
                    load();
                  },
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Row(children: [
                      Expanded(child: Text(o['order_no'].toString(), style: const TextStyle(fontWeight: FontWeight.bold))),
                      StatusChip(status: o['status'].toString(), label: L.status(o['status'].toString())),
                    ]),
                    const SizedBox(height: 6),
                    Text('${o['game_name']} — ${o['package_title']}'),
                    const SizedBox(height: 4),
                    Row(children: [
                      Text(dzd(o['price_dzd']), style: const TextStyle(color: kBlue, fontWeight: FontWeight.bold)),
                      const Spacer(),
                      Text(o['created_at'].toString().substring(0, 10), style: const TextStyle(color: kMuted, fontSize: 12)),
                    ]),
                  ]),
                );
              },
            ),
    );
  }
}

class OrderDetailScreen extends StatefulWidget {
  final int orderId;
  const OrderDetailScreen({super.key, required this.orderId});
  @override
  State<OrderDetailScreen> createState() => _OrderDetailScreenState();
}

class _OrderDetailScreenState extends State<OrderDetailScreen> {
  bool loading = true;
  bool busy = false;
  String? error;
  Map<String, dynamic>? order;
  List<dynamic> methods = [];

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      final r = await Future.wait([
        Api.get('/orders/${widget.orderId}'),
        Api.get('/payment-methods'),
      ]);
      order = Map<String, dynamic>.from(r[0] as Map);
      methods = List<dynamic>.from(r[1] as List);
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  Future<void> uploadProof() async {
    final x = await ImagePicker().pickImage(source: ImageSource.gallery, imageQuality: 85, maxWidth: 1600);
    if (x == null) return;
    setState(() => busy = true);
    try {
      await Api.uploadProof(widget.orderId, x.path);
      if (mounted) toast(context, L.t('proof_uploaded'));
      await load();
    } on ApiException catch (e) {
      if (mounted) toast(context, L.err(e.code));
    }
    if (mounted) setState(() => busy = false);
  }

  Future<void> cancel() async {
    setState(() => busy = true);
    try {
      await Api.post('/orders/${widget.orderId}/cancel');
      await load();
    } on ApiException catch (e) {
      if (mounted) toast(context, L.err(e.code));
    }
    if (mounted) setState(() => busy = false);
  }

  Widget _row(String k, String v) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(children: [
          Text(k, style: const TextStyle(color: kMuted)),
          const SizedBox(width: 12),
          Expanded(child: Text(v, textAlign: TextAlign.end)),
        ]),
      );

  @override
  Widget build(BuildContext context) {
    Widget body;
    if (loading && order == null) {
      body = const Center(child: CircularProgressIndicator());
    } else if (error != null || order == null) {
      body = ErrorBox(message: error ?? L.t('no_data'), onRetry: load, retryLabel: L.t('retry'));
    } else {
      final o = order!;
      final status = o['status'].toString();
      final proofs = (o['proofs'] ?? 0) as int;
      Map<String, dynamic>? pm;
      for (final m in methods) {
        if ((m as Map)['id'] == o['payment_method_id']) pm = Map<String, dynamic>.from(m);
      }
      final note = o['admin_note']?.toString();
      body = RefreshIndicator(
        onRefresh: load,
        child: ListView(padding: const EdgeInsets.all(16), children: [
          Panel(
            child: Column(children: [
              Row(children: [
                Expanded(child: SelectableText(o['order_no'].toString(), style: const TextStyle(fontWeight: FontWeight.bold, fontSize: 16))),
                StatusChip(status: status, label: L.status(status)),
              ]),
              const Divider(color: kLine),
              _row(L.t('game'), o['game_name'].toString()),
              _row(L.t('package'), o['package_title'].toString()),
              _row(L.t('player_id'), o['player_id'].toString()),
              _row(L.t('total'), dzd(o['price_dzd'])),
              _row(L.t('payment_method'), pm?['name']?.toString() ?? '-'),
            ]),
          ),
          if (note != null && note.isNotEmpty) ...[
            const SizedBox(height: 12),
            Panel(
              borderColor: const Color(0xFFF59E0B),
              child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                const Icon(Icons.info_outline, color: Color(0xFFF59E0B)),
                const SizedBox(width: 10),
                Expanded(child: Text('${L.t('admin_note')}: $note')),
              ]),
            ),
          ],
          if (status == 'pending_payment' || status == 'payment_review') ...[
            const SizedBox(height: 12),
            if (pm != null)
              Panel(
                borderColor: kBlue,
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(L.t('pay_to'), style: const TextStyle(color: kMuted)),
                  const SizedBox(height: 6),
                  SelectableText(pm['details'].toString(), style: const TextStyle(fontWeight: FontWeight.bold)),
                  const SizedBox(height: 6),
                  Text('${L.t('total')}: ${dzd(o['price_dzd'])}', style: const TextStyle(color: kBlue, fontWeight: FontWeight.bold)),
                ]),
              ),
            const SizedBox(height: 8),
            Text(status == 'payment_review' && proofs > 0 ? L.t('proof_received') : L.t('pay_hint'),
                style: const TextStyle(color: kMuted)),
            const SizedBox(height: 12),
            NeonButton(label: L.t('upload_proof'), busy: busy, onPressed: uploadProof),
            if (status == 'pending_payment') ...[
              const SizedBox(height: 8),
              TextButton(onPressed: busy ? null : cancel, child: Text(L.t('cancel_order'), style: const TextStyle(color: Color(0xFFEF4444)))),
            ],
          ],
        ]),
      );
    }
    return Scaffold(appBar: AppBar(title: Text(L.t('orders'))), body: body);
  }
}
