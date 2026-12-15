import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Injected at build time: --dart-define=API_URL=https://your-server.com
/// Only a public URL lives in the app. No passwords or secret keys.
const String apiUrl = String.fromEnvironment('API_URL', defaultValue: '');

class ApiException implements Exception {
  final String code;
  ApiException(this.code);
  @override
  String toString() => code;
}

class Api {
  static String? token;
  static final ValueNotifier<bool> loggedIn = ValueNotifier<bool>(false);

  static Future<void> load() async {
    final p = await SharedPreferences.getInstance();
    token = p.getString('token');
    loggedIn.value = token != null;
  }

  static Future<void> setSession(String t) async {
    final p = await SharedPreferences.getInstance();
    await p.setString('token', t);
    token = t;
    loggedIn.value = true;
  }

  static Future<void> logout() async {
    final p = await SharedPreferences.getInstance();
    await p.remove('token');
    token = null;
    loggedIn.value = false;
  }

  static Map<String, String> get _headers => {
        'Content-Type': 'application/json',
        if (token != null) 'Authorization': 'Bearer $token',
      };

  static dynamic _decode(http.Response r) {
    final data = r.body.isEmpty ? null : jsonDecode(utf8.decode(r.bodyBytes));
    if (r.statusCode == 401 && token != null) {
      logout();
    }
    if (r.statusCode >= 400) {
      final code = (data is Map && data['error'] != null)
          ? data['error'].toString()
          : 'http_${r.statusCode}';
      throw ApiException(code);
    }
    return data;
  }

  static Future<dynamic> _send(String method, String path, [Map<String, dynamic>? body]) async {
    if (apiUrl.isEmpty) throw ApiException('api_url_not_configured');
    final uri = Uri.parse('$apiUrl/api$path');
    try {
      late http.Response r;
      final enc = body == null ? null : jsonEncode(body);
      switch (method) {
        case 'POST':
          r = await http.post(uri, headers: _headers, body: enc);
          break;
        case 'PATCH':
          r = await http.patch(uri, headers: _headers, body: enc);
          break;
        default:
          r = await http.get(uri, headers: _headers);
      }
      return _decode(r);
    } on ApiException {
      rethrow;
    } catch (_) {
      throw ApiException('network_error');
    }
  }

  static Future<dynamic> get(String path) => _send('GET', path);
  static Future<dynamic> post(String path, [Map<String, dynamic>? body]) => _send('POST', path, body);
  static Future<dynamic> patch(String path, Map<String, dynamic> body) => _send('PATCH', path, body);

  static Future<void> uploadProof(int orderId, String filePath) async {
    if (apiUrl.isEmpty) throw ApiException('api_url_not_configured');
    try {
      final req = http.MultipartRequest('POST', Uri.parse('$apiUrl/api/orders/$orderId/proof'));
      req.headers['Authorization'] = 'Bearer $token';
      final lower = filePath.toLowerCase();
      final type = lower.endsWith('.png')
          ? MediaType('image', 'png')
          : lower.endsWith('.webp')
              ? MediaType('image', 'webp')
              : MediaType('image', 'jpeg');
      req.files.add(await http.MultipartFile.fromPath('proof', filePath, contentType: type));
      final res = await http.Response.fromStream(await req.send().timeout(const Duration(seconds: 60)));
      _decode(res);
    } on ApiException {
      rethrow;
    } catch (_) {
      throw ApiException('network_error');
    }
  }
}
