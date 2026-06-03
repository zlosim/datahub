import logging

import pytest

from tests.privileges.utils import (
    clear_polices,
    create_user,
    remove_user,
    set_base_platform_privileges_policy_status,
)
from tests.utils import TestSessionWrapper, login_as, wait_for_writes_to_sync

logger = logging.getLogger(__name__)

pytestmark = pytest.mark.no_cypress_suite1

TEST_USER_EMAIL = "system.data.user@smoke.datahub.test"
TEST_USER_URN = f"urn:li:corpuser:{TEST_USER_EMAIL}"
SYSTEM_STATE_URN = "urn:li:dataHubSystemState:smoke-test"


@pytest.fixture(scope="module")
def admin_session(auth_session):
    clear_polices(auth_session)
    set_base_platform_privileges_policy_status("INACTIVE", auth_session)
    wait_for_writes_to_sync()
    create_user(auth_session, TEST_USER_EMAIL, "user")
    wait_for_writes_to_sync()
    return auth_session


@pytest.fixture(scope="module", autouse=True)
def system_data_test_teardown(admin_session):
    yield
    remove_user(admin_session, TEST_USER_URN)
    clear_polices(admin_session)
    set_base_platform_privileges_policy_status("ACTIVE", admin_session)
    wait_for_writes_to_sync()


@pytest.fixture(scope="module")
def user_session():
    session = TestSessionWrapper(login_as(TEST_USER_EMAIL, "user"))
    yield session
    session.destroy()


def _entity_exists(session: TestSessionWrapper, urn: str) -> int:
    resp = session.get(
        f"{session.gms_url()}/openapi/v3/entity/exists",
        params={"urns": urn},
        timeout=30,
    )
    return resp.status_code


def _entity_get(session: TestSessionWrapper, urn: str) -> int:
    resp = session.get(
        f"{session.gms_url()}/openapi/v3/entity/entity",
        params={"urns": urn},
        timeout=30,
    )
    return resp.status_code


def test_system_data_hidden_from_default_user(admin_session, user_session):
    assert _entity_get(user_session, SYSTEM_STATE_URN) in {403, 404}
    assert _entity_exists(user_session, SYSTEM_STATE_URN) in {403, 404}


def test_system_data_stays_hidden_without_allow_flags(admin_session, user_session):
    """Even with broad platform policies disabled, hidden system data stays hidden."""
    assert _entity_get(user_session, SYSTEM_STATE_URN) in {403, 404}


def test_system_data_write_denied_for_user(user_session):
    proposal = {
        "proposal": {
            "entityType": "dataHubSystemState",
            "entityUrn": SYSTEM_STATE_URN,
            "changeType": "UPSERT",
            "aspectName": "dataHubSystemStateProperties",
            "aspect": {"value": "blocked"},
        }
    }
    resp = user_session.post(
        f"{user_session.gms_url()}/openapi/v3/entity/ingest",
        json=proposal,
        timeout=30,
    )
    assert resp.status_code in {403, 422, 400}
