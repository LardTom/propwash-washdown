import importlib
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "wdkit"))
sys.path.insert(0, str(HERE))

MODULES = ("drone", "equipment", "dirt", "jet")


def main(names):
    for name in names or MODULES:
        importlib.import_module(name).generate()
        print(f"{name}: erzeugt")


if __name__ == "__main__":
    main(sys.argv[1:])
