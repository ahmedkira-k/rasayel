"""Merge the shipped catalog with the user's own changes.

The app never stores "the final list". It stores only how the user differs
from the defaults, so a catalog update can add verses without touching the
user's choices. Same rules as the Android app (see data/merge_tests.json).
"""
from __future__ import annotations

from dataclasses import dataclass, field


@dataclass
class UserState:
    seen_catalog_version: int = 0
    disabled_defaults: list[str] = field(default_factory=list)
    custom: list[str] = field(default_factory=list)

    @staticmethod
    def from_dict(d: dict) -> "UserState":
        return UserState(
            int(d.get("seen_catalog_version", 0)),
            list(d.get("disabled_defaults", [])),
            list(d.get("custom", [])),
        )

    def to_dict(self) -> dict:
        return {
            "seen_catalog_version": self.seen_catalog_version,
            "disabled_defaults": self.disabled_defaults,
            "custom": self.custom,
        }


def default_ids(catalog: dict) -> list[str]:
    return [v["id"] for v in catalog["verses"]]


def active_ids(catalog: dict, state: UserState) -> list[str]:
    """Defaults in catalog order (minus disabled), then the user's own, no duplicates."""
    disabled = set(state.disabled_defaults)
    out: list[str] = []
    seen: set[str] = set()
    for vid in default_ids(catalog) + state.custom:
        if vid in seen:
            continue
        if vid in disabled:
            continue
        seen.add(vid)
        out.append(vid)
    return out


def new_ids(catalog: dict, state: UserState) -> list[str]:
    """Defaults added after the version the user last saw, and not disabled."""
    disabled = set(state.disabled_defaults)
    return [
        v["id"]
        for v in catalog["verses"]
        if int(v["added_in"]) > state.seen_catalog_version and v["id"] not in disabled
    ]


def remove(catalog: dict, state: UserState, vid: str) -> None:
    if vid in state.custom:
        state.custom.remove(vid)
    if vid in default_ids(catalog) and vid not in state.disabled_defaults:
        state.disabled_defaults.append(vid)


def add(catalog: dict, state: UserState, vid: str) -> None:
    if vid in state.disabled_defaults:  # a default the user removed earlier: bring it back
        state.disabled_defaults.remove(vid)
        return
    if vid in default_ids(catalog) or vid in state.custom:
        return
    state.custom.append(vid)


def restore_defaults(state: UserState) -> None:
    state.disabled_defaults.clear()


def mark_seen(catalog: dict, state: UserState) -> None:
    state.seen_catalog_version = int(catalog["catalog_version"])
