#!/bin/sh
# Convert a fine-tuned checkpoint (or the base model) to the phone format.
#   ./export.sh runs/multi out/multi
#
# Runs in its own environment because the converter needs a newer transformers than training does:
#   uv venv .venv-export --python 3.12
#   uv pip install -p .venv-export litert-torch==0.10.0 "litert-lm-builder<0.19" jax==0.6.2 jaxlib==0.6.2
# Pins that matter with litert-torch 0.10.0 (all three fail without them):
#   jax 0.6.2              newer jax emits an op the converter's StableHLO cannot serialize
#   litert-lm-builder 0.18 0.19 removed TfLiteModelType, which the bundler still calls
#   export_stubs/          the converter imports a schema from tensorflow, which cannot be installed
#                          next to it (LLVM "registered more than once" abort)
# use_jinja_template=False: the HF chat template reads tools as {function:{name}}, the runtime
#                          passes {name}; without a template its built-in FunctionGemma
#                          formatter writes the prompt, as in Google's own bundles
set -e
cd "$(dirname "$0")"
PYTHONPATH=export_stubs .venv-export/bin/litert-torch export_hf "$1" "$2" \
  --cache_length=2048 --prefill_lengths=256 \
  --quantization_recipe=dynamic_wi8_afp32 \
  --litert_lm_model_type_override=function_gemma \
  --use_jinja_template=False \
  --bundle_litert_lm=True
ls -la "$2"
