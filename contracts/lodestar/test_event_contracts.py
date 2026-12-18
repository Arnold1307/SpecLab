import json
from pathlib import Path

import jsonschema
import pytest


ROOT = Path(__file__).parent
EVENTS = {
    "idea-accepted": "idea.accepted",
    "idea-rejected": "idea.rejected",
}


@pytest.mark.parametrize(("name", "event_type"), EVENTS.items())
def test_lodestar_event_fixture_matches_pinned_contract(name, event_type):
    event = json.loads((ROOT / "fixtures" / f"{name}.json").read_text("utf-8"))
    schema = json.loads((ROOT / "schemas" / f"{name}.payload.schema.json").read_text("utf-8"))

    jsonschema.Draft202012Validator.check_schema(schema)
    jsonschema.validate(event["payload"], schema)
    assert event["event_type"] == event_type
    assert event["source"]["system"] == "lodestar"
