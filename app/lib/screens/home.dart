import 'package:flutter/material.dart';
import '../api.dart';
import '../i18n.dart';
import '../theme.dart';
import 'game.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});
  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  bool loading = true;
  String? error;
  List<dynamic> games = [];
  List<dynamic> offers = [];
  List<dynamic> latest = [];
  List<dynamic> recent = [];
  final search = TextEditingController();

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
      final q = Uri.encodeQueryComponent(search.text.trim());
      final r = await Future.wait([
        Api.get('/games?q=$q'),
        Api.get('/offers'),
        Api.get('/latest-packages'),
        Api.get('/recent-orders'),
      ]);
      games = List<dynamic>.from(r[0] as List);
      offers = List<dynamic>.from(r[1] as List);
      latest = List<dynamic>.from(r[2] as List);
      recent = List<dynamic>.from(r[3] as List);
    } on ApiException catch (e) {
      error = L.err(e.code);
    }
    if (mounted) setState(() => loading = false);
  }

  void openGame(Map<String, dynamic> g) {
    Navigator.of(context).push(MaterialPageRoute(builder: (_) => GameScreen(game: g)));
  }

  Map<String, dynamic> gameById(dynamic id, dynamic name) {
    for (final g in games) {
      if (g['id'] == id) return Map<String, dynamic>.from(g as Map);
    }
    return {'id': id, 'name': name, 'currency_name': '', 'id_label': 'Player ID'};
  }

  Widget section(String title) => Padding(
        padding: const EdgeInsets.fromLTRB(0, 20, 0, 10),
        child: Text(title, style: const TextStyle(fontSize: 17, fontWeight: FontWeight.bold)),
      );

  Widget gameCard(Map<String, dynamic> g) {
    final img = g['image_url'] as String?;
    return Panel(
      onTap: () => openGame(g),
      padding: const EdgeInsets.all(10),
      child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
        Expanded(
          child: ClipRRect(
            borderRadius: BorderRadius.circular(10),
            child: (img != null && img.isNotEmpty)
                ? Image.network(img, fit: BoxFit.cover, width: double.infinity,
                    errorBuilder: (_, __, ___) => const Icon(Icons.sports_esports, size: 42, color: kViolet))
                : const Icon(Icons.sports_esports, size: 42, color: kViolet),
          ),
        ),
        const SizedBox(height: 8),
        Text(g['name'].toString(), maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.bold)),
        Text(g['currency_name'].toString(), style: const TextStyle(color: kMuted, fontSize: 12)),
      ]),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (loading && games.isEmpty && error == null) {
      return const Center(child: CircularProgressIndicator());
    }
    if (error != null) {
      return ErrorBox(message: error!, onRetry: load, retryLabel: L.t('retry'));
    }
    return RefreshIndicator(
      onRefresh: load,
      child: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          const Center(child: LogoText()),
          const SizedBox(height: 16),
          TextField(
            controller: search,
            textInputAction: TextInputAction.search,
            onSubmitted: (_) => load(),
            decoration: InputDecoration(
              hintText: L.t('search'),
              prefixIcon: const Icon(Icons.search),
            ),
          ),
          section(L.t('games')),
          if (games.isEmpty)
            Text(L.t('no_data'), style: const TextStyle(color: kMuted))
          else
            GridView.count(
              crossAxisCount: 2,
              shrinkWrap: true,
              physics: const NeverScrollableScrollPhysics(),
              mainAxisSpacing: 12,
              crossAxisSpacing: 12,
              childAspectRatio: 1.1,
              children: games.map((g) => gameCard(Map<String, dynamic>.from(g as Map))).toList(),
            ),
          if (offers.isNotEmpty) ...[
            section(L.t('offers')),
            SizedBox(
              height: 118,
              child: ListView.separated(
                scrollDirection: Axis.horizontal,
                itemCount: offers.length,
                separatorBuilder: (_, __) => const SizedBox(width: 10),
                itemBuilder: (_, i) {
                  final o = offers[i] as Map;
                  return SizedBox(
                    width: 190,
                    child: Panel(
                      borderColor: kViolet,
                      onTap: () => openGame(gameById(o['game_id'], o['game_name'])),
                      child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisAlignment: MainAxisAlignment.center, children: [
                        Text(o['game_name'].toString(), style: const TextStyle(color: kMuted, fontSize: 12)),
                        Text(o['title'].toString(), maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.bold)),
                        const SizedBox(height: 4),
                        Text(dzd(o['price_dzd']), style: const TextStyle(color: kBlue, fontWeight: FontWeight.bold)),
                        if (o['old_price_dzd'] != null)
                          Text(dzd(o['old_price_dzd']), style: const TextStyle(color: kMuted, fontSize: 12, decoration: TextDecoration.lineThrough)),
                      ]),
                    ),
                  );
                },
              ),
            ),
          ],
          if (latest.isNotEmpty) ...[
            section(L.t('latest')),
            ...latest.map((p) {
              final m = p as Map;
              return Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Panel(
                  onTap: () => openGame(gameById(m['game_id'], m['game_name'])),
                  child: Row(children: [
                    Expanded(child: Text('${m['game_name']} — ${m['title']}')),
                    Text(dzd(m['price_dzd']), style: const TextStyle(color: kBlue, fontWeight: FontWeight.bold)),
                  ]),
                ),
              );
            }),
          ],
          if (recent.isNotEmpty) ...[
            section(L.t('recent')),
            ...recent.map((r) {
              final m = r as Map;
              return Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: Row(children: [
                  const Icon(Icons.check_circle, size: 16, color: Color(0xFF22C55E)),
                  const SizedBox(width: 8),
                  Expanded(child: Text('${m['game_name']} — ${m['package_title']}', style: const TextStyle(color: kMuted))),
                ]),
              );
            }),
          ],
          const SizedBox(height: 16),
        ],
      ),
    );
  }
}
