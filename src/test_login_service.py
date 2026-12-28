import unittest

from login_service import LoginService


class LoginServiceTests(unittest.TestCase):
    def test_delegates_password_verification_and_returns_success(self):
        service = LoginService(lambda username, password: username == "teacher" and password == "secure")

        self.assertTrue(service.login("teacher", "secure"))

    def test_uses_generic_error_for_invalid_credentials(self):
        service = LoginService(lambda _username, _password: False)

        with self.assertRaisesRegex(ValueError, "Identifiant ou mot de passe incorrect"):
            service.login("unknown", "wrong")

    def test_rejects_missing_verifier(self):
        with self.assertRaisesRegex(ValueError, "vérificateur"):
            LoginService(None)
