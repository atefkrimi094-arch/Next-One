"""Entry point for frozen builds.

The package uses relative imports, so it cannot be executed as a script
directly. This module gives the freezer a plain script to analyse.
"""

import sys

from blackleg.cli import main

if __name__ == "__main__":
    sys.exit(main())
