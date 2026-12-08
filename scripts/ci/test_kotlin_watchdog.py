"""Regressions for detecting a silent Gradle test worker."""
import unittest
from unittest.mock import patch

from kotlin_watchdog import Progress


class ProgressTest(unittest.TestCase):
    def test_other_output_does_not_hide_an_active_test(self):
        with patch("kotlin_watchdog.time.monotonic", side_effect=[0, 1, 2, 3]):
            progress = Progress()
            progress.observe("Foo > first STARTED")
            progress.observe("Bar > second STARTED")
            progress.observe("Foo > first PASSED")
            progress.observe("Unrelated Gradle output")
            self.assertEqual(progress.status(), (3, "Foo > first PASSED", ["Bar > second"]))
