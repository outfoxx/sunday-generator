from uuid import UUID

from litestar import Litestar
from behavior_api.identifiers_server import create_identifiers_router


class Identifiers:
    def __init__(self):
        self.calls = 0

    async def read(self, id: UUID, other: UUID | None, fallback: UUID) -> str:
        assert isinstance(id, UUID) and isinstance(fallback, UUID)
        assert other is None or isinstance(other, UUID)
        self.calls += 1
        return "|".join([str(id).upper(), str(other).upper() if other else "absent", str(fallback).upper(), str(self.calls)])


app = Litestar([create_identifiers_router(Identifiers())])
