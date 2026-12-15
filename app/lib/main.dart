import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'api.dart';
import 'i18n.dart';
import 'theme.dart';
import 'screens/auth.dart';
import 'screens/shell.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await L.init();
  await Api.load();
  runApp(const App());
}

class App extends StatelessWidget {
  const App({super.key});

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<String>(
      valueListenable: L.lang,
      builder: (_, lang, __) => MaterialApp(
        title: 'GAME CHARGE PRO',
        debugShowCheckedModeBanner: false,
        theme: buildTheme(),
        locale: Locale(lang), // Arabic => RTL automatically
        supportedLocales: const [Locale('ar'), Locale('fr')],
        localizationsDelegates: const [
          GlobalMaterialLocalizations.delegate,
          GlobalWidgetsLocalizations.delegate,
          GlobalCupertinoLocalizations.delegate,
        ],
        home: ValueListenableBuilder<bool>(
          valueListenable: Api.loggedIn,
          builder: (_, ok, __) => ok ? const Shell() : const AuthScreen(),
        ),
      ),
    );
  }
}
