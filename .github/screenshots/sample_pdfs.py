"""Makes a few plain sample PDFs (no real documents) for the screenshot run."""
import os, sys

def pdf(path, title, lines, pages=1):
    objs = ["<< /Type /Catalog /Pages 2 0 R >>", None,
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>"]
    kids = []
    for n in range(pages):
        c = ["0.93 0.95 0.97 rg 0 712 612 80 re f",
             f"BT /F2 26 Tf 0.10 0.13 0.18 rg 54 742 Td ({title}) Tj ET",
             f"BT /F1 11 Tf 0.45 0.48 0.53 rg 54 722 Td (Page {n + 1} of {pages}) Tj ET"]
        y = 670
        for line in lines:
            c.append(f"BT /F1 13 Tf 0.20 0.22 0.26 rg 54 {y} Td ({line}) Tj ET")
            y -= 24
        for k in range(9):
            w = 504 if k % 3 else 380
            c.append(f"0.84 0.86 0.89 rg 54 {y - 20 - k * 26} {w} 9 re f")
        stream = "\n".join(c)
        objs.append(f"<< /Length {len(stream)} >>\nstream\n{stream}\nendstream")
        content_id = len(objs)
        objs.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents {content_id} 0 R >>")
        kids.append(f"{len(objs)} 0 R")
    objs[1] = f"<< /Type /Pages /Kids [{' '.join(kids)}] /Count {pages} >>"
    out = b"%PDF-1.4\n"
    offsets = []
    for i, o in enumerate(objs, 1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n{o}\nendobj\n".encode("latin-1")
    xref = len(out)
    out += f"xref\n0 {len(objs) + 1}\n0000000000 65535 f \n".encode()
    for off in offsets:
        out += f"{off:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {len(objs) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    with open(path, "wb") as f:
        f.write(out)

d = sys.argv[1]
os.makedirs(d, exist_ok=True)
pdf(f"{d}/a.pdf", "Hardware store receipt", ["Order 1042", "Paint, brushes, tape", "Total paid by card"], 1)
pdf(f"{d}/b.pdf", "Lease renewal", ["Apartment 4B", "Twelve month term", "Signatures on page 3"], 3)
pdf(f"{d}/c.pdf", "Car insurance card", ["Policy holder copy", "Keep in the glove box"], 2)
pdf(f"{d}/d.pdf", "Warranty - dishwasher", ["Model DW-300", "Two year parts and labor"], 1)
