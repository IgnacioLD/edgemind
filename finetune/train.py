"""Fine-tune FunctionGemma on the generated router data (full fine-tune, Google's settings).

Run from finetune/:  .venv/bin/python train.py runs/multi --bare data/train.??.jsonl data/train.??.stt.jsonl

--bare trains without tool declarations in the prompt: the model memorises the fixed tool set, so
a request costs about 40 prompt tokens instead of about 1,100, at training time and on the phone.
"""
import argparse
import json
from pathlib import Path

import torch
import torch.nn.functional as F
from transformers import AutoModelForCausalLM, AutoTokenizer, Trainer, TrainingArguments

BASE = "google/functiongemma-270m-it"
TOOLS = json.loads((Path(__file__).parent / "tools.json").read_text())
TOOLSETS = {"core": TOOLS["core"], "obsidian": TOOLS["core"] + TOOLS["obsidian"]}
NOTES_ON = " Notes are enabled."  # bare prompts have no declarations to show the optional note tools


def render(tok, row, bare, with_call=True):
    """The exact prompt text. The app must send the same developer text or accuracy collapses."""
    messages = [dict(m) for m in (row["messages"] if with_call else row["messages"][:2])]
    if bare and row["toolset"] == "obsidian":
        messages[0]["content"] += NOTES_ON
    return tok.apply_chat_template(
        messages, tools=None if bare else TOOLSETS[row["toolset"]], tokenize=False, add_generation_prompt=not with_call
    )


def encode(tok, row, bare):
    prompt = render(tok, row, bare, with_call=False)
    full = render(tok, row, bare)
    assert full.startswith(prompt)
    p = tok(prompt, add_special_tokens=False).input_ids
    c = tok(full[len(prompt):], add_special_tokens=False).input_ids
    return {"input_ids": p + c, "labels": [-100] * len(p) + c}


class CallOnlyLoss(Trainer):
    # The stock loss runs the 262k-entry output layer over every position and then ignores all but
    # the call tokens. Batches are left-padded to one fixed length, so the call is always in the
    # last `tail` positions: logits are computed only there, and every step has the same tensor
    # shapes (varying shapes make the MPS backend leak until the Mac swaps).
    tail = 0

    def compute_loss(self, model, inputs, return_outputs=False, **kwargs):
        labels = inputs.pop("labels")[:, -self.tail:]
        hidden = model.model(**inputs).last_hidden_state[:, -self.tail - 1:-1]
        logits = model.lm_head(hidden).float()
        loss = F.cross_entropy(logits.reshape(-1, logits.shape[-1]), labels.reshape(-1), ignore_index=-100)
        return (loss, None) if return_outputs else loss


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("data", nargs="+", help="typed and transcribed (.stt) files together")
    ap.add_argument("--bare", action="store_true")
    ap.add_argument("--batch", type=int, default=8)
    ap.add_argument("--max-steps", type=int, default=-1)
    args = ap.parse_args()

    tok = AutoTokenizer.from_pretrained(BASE)
    model = AutoModelForCausalLM.from_pretrained(BASE, dtype=torch.float32, attn_implementation="eager")
    assert model.config.final_logit_softcapping is None, "CallOnlyLoss skips logit soft-capping"
    data = [encode(tok, json.loads(line), args.bare) for path in args.data for line in open(path)]
    print(f"{len(data)} examples, longest {max(len(d['input_ids']) for d in data)} tokens")
    print("target of first example:", tok.decode([t for t in data[0]["labels"] if t != -100]))

    length = max(len(d["input_ids"]) for d in data)
    CallOnlyLoss.tail = max(sum(t != -100 for t in d["labels"]) for d in data)

    def collate(batch):
        pad = lambda seq, fill: [fill] * (length - len(seq)) + seq  # noqa: E731
        return {
            "input_ids": torch.tensor([pad(b["input_ids"], tok.pad_token_id) for b in batch]),
            "attention_mask": torch.tensor([pad([1] * len(b["input_ids"]), 0) for b in batch]),
            "labels": torch.tensor([pad(b["labels"], -100) for b in batch]),
        }

    CallOnlyLoss(
        model=model,
        train_dataset=data,
        data_collator=collate,
        args=TrainingArguments(
            output_dir=args.out,
            num_train_epochs=2,
            max_steps=args.max_steps,
            # Effective batch 32, as in Google's Mobile Actions notebook.
            per_device_train_batch_size=args.batch,
            gradient_accumulation_steps=32 // args.batch,
            learning_rate=1e-5,
            lr_scheduler_type="cosine",
            optim="adamw_torch",
            logging_steps=20,
            # One rolling checkpoint, so a stopped run resumes instead of starting over.
            save_strategy="steps",
            save_steps=250,
            save_total_limit=1,
            save_only_model=False,
            report_to="none",
            dataloader_pin_memory=False,
            dataloader_drop_last=True,  # a short last batch would be a new shape
        ),
    ).train(resume_from_checkpoint=any(Path(args.out).glob("checkpoint-*")))
    model.save_pretrained(args.out)
    tok.save_pretrained(args.out)


if __name__ == "__main__":
    main()
