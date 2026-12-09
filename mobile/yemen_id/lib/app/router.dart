import 'package:go_router/go_router.dart';

import '../features/codes/add_code_screen.dart';
import '../features/codes/codes_screen.dart';
import '../features/enroll/enroll_screen.dart';
import '../features/home/home_shell.dart';
import '../features/lock/lock_screen.dart';
import '../features/requests/challenge_screen.dart';
import '../features/requests/consent_screen.dart';
import '../features/requests/requests_screen.dart';
import '../features/settings/settings_screen.dart';
import '../features/welcome/welcome_screen.dart';
import 'session.dart';

GoRouter buildRouter(AppSession session) => GoRouter(
  initialLocation: '/home/requests',
  refreshListenable: session,
  redirect: (context, state) {
    final at = state.matchedLocation;
    switch (session.stage) {
      case SessionStage.welcome:
        // Enrollment keeps the user on /enroll until the PIN is set, even once the device is bound.
        return at == '/welcome' || at == '/enroll' ? null : '/welcome';
      case SessionStage.needsPin:
        return at == '/enroll' ? null : '/enroll?resume=pin';
      case SessionStage.locked:
        return at == '/lock' ? null : '/lock';
      case SessionStage.unlocked:
        return at == '/welcome' || at == '/enroll' || at == '/lock' ? '/home/requests' : null;
    }
  },
  routes: [
    GoRoute(path: '/welcome', builder: (_, _) => const WelcomeScreen()),
    GoRoute(
      path: '/enroll',
      builder: (_, state) => EnrollScreen(resumeAtPin: state.uri.queryParameters['resume'] == 'pin'),
    ),
    GoRoute(path: '/lock', builder: (_, _) => const LockScreen()),
    StatefulShellRoute.indexedStack(
      builder: (_, _, shell) => HomeShell(shell: shell),
      branches: [
        StatefulShellBranch(
          routes: [GoRoute(path: '/home/requests', builder: (_, _) => const RequestsScreen())],
        ),
        StatefulShellBranch(
          routes: [GoRoute(path: '/home/codes', builder: (_, _) => const CodesScreen())],
        ),
        StatefulShellBranch(
          routes: [GoRoute(path: '/home/settings', builder: (_, _) => const SettingsScreen())],
        ),
      ],
    ),
    GoRoute(
      path: '/consent/:id',
      builder: (_, state) => ConsentScreen(id: state.pathParameters['id']!),
    ),
    GoRoute(
      path: '/challenge/:id',
      builder: (_, state) => ChallengeScreen(id: state.pathParameters['id']!),
    ),
    GoRoute(path: '/codes/add', builder: (_, _) => const AddCodeScreen()),
  ],
);
