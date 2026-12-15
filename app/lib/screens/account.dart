import 'package:flutter/material.dart';
import '../api.dart';
import '../i18n.dart';
import '../theme.dart';

class NotificationsScreen extends StatefulWidget {
  const NotificationsScreen({super.key});
  @override
  State<NotificationsScreen> createState() => _NotificationsScreenState();
}

class _NotificationsScreenState extends State<NotificationsScreen> {
  bool loading = true;
  String? error;
  List<dynamic> items = [];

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
      items = List<dynamic>.from(await Api.get('/notifications') as List);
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
      child: items.isEmpty
          ? ListView(children: [
              const SizedBox(height: 120),
              Center(child: Text(L.t('no_data'), style: const TextStyle(color: kMuted))),
            ])
          : ListView.separated(
              padding: const EdgeInsets.all(16),
              itemCount: items.length,
              separatorBuilder: (_, __) => const SizedBox(height: 10),
              itemBuilder: (_, i) {
                final n = items[i] as Map;
                return Panel(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(n['title'].toString(), style: const TextStyle(fontWeight: FontWeight.bold)),
                    const SizedBox(height: 4),
                    Text(n['body'].toString()),
                    const SizedBox(height: 6),
                    Text(n['created_at'].toString().substring(0, 10), style: const TextStyle(color: kMuted, fontSize: 12)),
                  ]),
                );
              },
            ),
    );
  }
}

class ProfileScreen extends StatefulWidget {
  const ProfileScreen({super.key});
  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  bool loading = true;
  bool busy = false;
  String? error;
  String email = '';
  final name = TextEditingController();
  final phone = TextEditingController();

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
      final me = await Api.get('/me') as Map;
      name.text = me['name']?.toString() ?? '';
      phone.text = me['phone']?.toString() ?? '';
      email = me['email']?.toString() ?? '';
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  Future<void> save() async {
    setState(() => busy = true);
    try {
      await Api.patch('/me', {'name': name.text, 'phone': phone.text});
      if (mounted) toast(context, L.t('saved'));
    } on ApiException catch (e) {
      if (mounted) toast(context, L.err(e.code));
    }
    if (mounted) setState(() => busy = false);
  }

  @override
  Widget build(BuildContext context) {
    if (loading) return const Center(child: CircularProgressIndicator());
    if (error != null) return ErrorBox(message: error!, onRetry: load, retryLabel: L.t('retry'));
    final ar = L.lang.value == 'ar';
    return ListView(padding: const EdgeInsets.all(16), children: [
      Text(email, style: const TextStyle(color: kMuted)),
      const SizedBox(height: 12),
      TextField(controller: name, decoration: InputDecoration(labelText: L.t('name'))),
      const SizedBox(height: 12),
      TextField(controller: phone, keyboardType: TextInputType.phone, decoration: InputDecoration(labelText: L.t('phone'))),
      const SizedBox(height: 12),
      NeonButton(label: L.t('save'), busy: busy, onPressed: save),
      const SizedBox(height: 24),
      Text(L.t('language'), style: const TextStyle(color: kMuted)),
      const SizedBox(height: 8),
      Row(children: [
        Expanded(child: OutlinedButton(onPressed: ar ? null : () => L.set('ar'), child: const Text('العربية'))),
        const SizedBox(width: 10),
        Expanded(child: OutlinedButton(onPressed: ar ? () => L.set('fr') : null, child: const Text('Français'))),
      ]),
      const SizedBox(height: 16),
      Panel(
        onTap: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const SupportScreen())),
        child: Row(children: [
          const Icon(Icons.support_agent, color: kBlue),
          const SizedBox(width: 10),
          Expanded(child: Text(L.t('support'))),
          const Icon(Icons.chevron_right),
        ]),
      ),
      const SizedBox(height: 16),
      TextButton(
        onPressed: Api.logout,
        child: Text(L.t('logout'), style: const TextStyle(color: Color(0xFFEF4444))),
      ),
    ]);
  }
}

class SupportScreen extends StatefulWidget {
  const SupportScreen({super.key});
  @override
  State<SupportScreen> createState() => _SupportScreenState();
}

class _SupportScreenState extends State<SupportScreen> {
  bool loading = true;
  bool busy = false;
  String? error;
  List<dynamic> items = [];
  final msg = TextEditingController();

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
      items = List<dynamic>.from(await Api.get('/support') as List);
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  Future<void> send() async {
    if (msg.text.trim().length < 3) return;
    setState(() => busy = true);
    try {
      await Api.post('/support', {'message': msg.text.trim()});
      msg.clear();
      await load();
    } on ApiException catch (e) {
      if (mounted) toast(context, L.err(e.code));
    }
    if (mounted) setState(() => busy = false);
  }

  @override
  Widget build(BuildContext context) {
    Widget list;
    if (loading) {
      list = const Center(child: CircularProgressIndicator());
    } else if (error != null) {
      list = ErrorBox(message: error!, onRetry: load, retryLabel: L.t('retry'));
    } else {
      list = ListView.separated(
        padding: const EdgeInsets.all(16),
        itemCount: items.length,
        separatorBuilder: (_, __) => const SizedBox(height: 10),
        itemBuilder: (_, i) {
          final m = items[i] as Map;
          final reply = m['reply']?.toString();
          return Panel(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(m['message'].toString()),
              const Divider(color: kLine),
              Text(
                reply == null || reply.isEmpty ? L.t('no_reply') : '${L.t('support_reply')}: $reply',
                style: TextStyle(color: reply == null || reply.isEmpty ? kMuted : kBlue),
              ),
            ]),
          );
        },
      );
    }
    return Scaffold(
      appBar: AppBar(title: Text(L.t('support'))),
      body: Column(children: [
        Expanded(child: list),
        SafeArea(
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Row(children: [
              Expanded(child: TextField(controller: msg, minLines: 1, maxLines: 4, decoration: InputDecoration(hintText: L.t('message')))),
              const SizedBox(width: 8),
              IconButton.filled(onPressed: busy ? null : send, icon: const Icon(Icons.send)),
            ]),
          ),
        ),
      ]),
    );
  }
}
