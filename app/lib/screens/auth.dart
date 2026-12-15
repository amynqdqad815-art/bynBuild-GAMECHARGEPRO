import 'package:flutter/material.dart';
import '../api.dart';
import '../i18n.dart';
import '../theme.dart';

class AuthScreen extends StatefulWidget {
  const AuthScreen({super.key});
  @override
  State<AuthScreen> createState() => _AuthScreenState();
}

class _AuthScreenState extends State<AuthScreen> {
  bool register = false;
  bool busy = false;
  String? error;
  final name = TextEditingController();
  final email = TextEditingController();
  final phone = TextEditingController();
  final password = TextEditingController();

  Future<void> submit() async {
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final body = register
          ? {'name': name.text, 'email': email.text, 'phone': phone.text, 'password': password.text}
          : {'email': email.text, 'password': password.text};
      final d = await Api.post(register ? '/auth/register' : '/auth/login', body);
      await Api.setSession(d['token'] as String);
    } on ApiException catch (e) {
      if (mounted) setState(() => error = L.err(e.code));
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: Center(
          child: SingleChildScrollView(
            padding: const EdgeInsets.all(24),
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 420),
              child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
                Align(
                  alignment: AlignmentDirectional.centerEnd,
                  child: TextButton(
                    onPressed: () => L.set(L.lang.value == 'ar' ? 'fr' : 'ar'),
                    child: Text(L.lang.value == 'ar' ? 'Français' : 'العربية'),
                  ),
                ),
                const SizedBox(height: 8),
                const Center(child: LogoText(size: 26)),
                const SizedBox(height: 32),
                if (register) ...[
                  TextField(controller: name, decoration: InputDecoration(labelText: L.t('name'))),
                  const SizedBox(height: 12),
                  TextField(controller: phone, keyboardType: TextInputType.phone, decoration: InputDecoration(labelText: L.t('phone'))),
                  const SizedBox(height: 12),
                ],
                TextField(
                  controller: email,
                  keyboardType: TextInputType.emailAddress,
                  autocorrect: false,
                  decoration: InputDecoration(labelText: L.t('email')),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: password,
                  obscureText: true,
                  decoration: InputDecoration(labelText: L.t('password')),
                  onSubmitted: (_) => submit(),
                ),
                if (error != null) ...[
                  const SizedBox(height: 12),
                  Text(error!, style: const TextStyle(color: Color(0xFFEF4444))),
                ],
                const SizedBox(height: 20),
                NeonButton(label: L.t(register ? 'register' : 'login'), onPressed: submit, busy: busy),
                const SizedBox(height: 8),
                TextButton(
                  onPressed: () => setState(() {
                    register = !register;
                    error = null;
                  }),
                  child: Text(L.t(register ? 'have_account' : 'no_account')),
                ),
              ]),
            ),
          ),
        ),
      ),
    );
  }
}
