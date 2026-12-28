from collections.abc import Callable


class LoginService:
    def __init__(self, credential_verifier: Callable[[str, str], bool]):
        if not callable(credential_verifier):
            raise ValueError("Un vérificateur d'identifiants sécurisé est obligatoire")
        self._credential_verifier = credential_verifier

    @staticmethod
    def validate(username, password):
        if not username or not password:
            raise ValueError("Identifiant et mot de passe obligatoires")

    def login(self, username, password):
        self.validate(username, password)
        if not self._credential_verifier(username, password):
            raise ValueError("Identifiant ou mot de passe incorrect")
        return True
