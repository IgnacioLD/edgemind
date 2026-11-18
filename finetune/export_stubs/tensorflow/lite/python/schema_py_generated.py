# litert-torch 0.10.0 imports the TFLite schema from tensorflow at import time, but installing
# tensorflow next to litert-converter aborts with an LLVM "registered more than once" error.
# The same generated schema ships in ai_edge_litert, so re-export it under the name it wants.
from ai_edge_litert.schema_py_generated import *  # noqa: F401,F403
