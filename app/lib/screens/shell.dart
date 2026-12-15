import 'package:flutter/material.dart';
import '../i18n.dart';
import '../theme.dart';
import 'home.dart';
import 'orders.dart';
import 'account.dart';

class Shell extends StatefulWidget {
  const Shell({super.key});
  @override
  State<Shell> createState() => _ShellState();
}

class _ShellState extends State<Shell> {
  int index = 0;

  @override
  Widget build(BuildContext context) {
    // Pages are rebuilt on each tab switch so they always load fresh data.
    final pages = <Widget>[
      const HomeScreen(),
      const OrdersScreen(),
      const NotificationsScreen(),
      const ProfileScreen(),
    ];
    return Scaffold(
      body: SafeArea(child: pages[index]),
      bottomNavigationBar: BottomNavigationBar(
        type: BottomNavigationBarType.fixed,
        backgroundColor: kPanel,
        selectedItemColor: kBlue,
        unselectedItemColor: kMuted,
        currentIndex: index,
        onTap: (i) => setState(() => index = i),
        items: [
          BottomNavigationBarItem(icon: const Icon(Icons.sports_esports), label: L.t('home')),
          BottomNavigationBarItem(icon: const Icon(Icons.receipt_long), label: L.t('orders')),
          BottomNavigationBarItem(icon: const Icon(Icons.notifications), label: L.t('notifications')),
          BottomNavigationBarItem(icon: const Icon(Icons.person), label: L.t('profile')),
        ],
      ),
    );
  }
}
