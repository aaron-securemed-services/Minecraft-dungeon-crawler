"""Turns the generated cheat sheet (run/cheatsheet/cheatsheet.json) into docs/cheatsheet.xlsx.

Usage: python3 tools/cheatsheet_xlsx.py run/cheatsheet/cheatsheet.json docs/cheatsheet.xlsx
Needs openpyxl (pip install openpyxl).
"""
import json
import sys

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill
from openpyxl.utils import get_column_letter

src, out = sys.argv[1], sys.argv[2]
sections = json.load(open(src, encoding="utf-8"))

HEAD = PatternFill("solid", fgColor="3B2A5C")
BAND = PatternFill("solid", fgColor="F3EFFA")
WIDE = {"What it does", "How", "Details", "Notes", "Normal monsters", "Crafting recipe (any shape)", "Parts", "Cost", "Item"}

wb = Workbook()
index = wb.active
index.title = "Contents"
index["A1"] = "Dungeon Crawl Cheat Sheet"
index["A1"].font = Font(bold=True, size=16, color="3B2A5C")
index["A2"] = "Generated from the mod's own data. One tab per topic; click a name to jump there."
index["A2"].font = Font(italic=True, color="666666")
index.column_dimensions["A"].width = 34
index.column_dimensions["B"].width = 110

for i, s in enumerate(sections):
    name = s["title"].replace("'", "").replace("/", "-").replace("(", "").replace(")", "")[:31]
    ws = wb.create_sheet(name)
    link = index.cell(row=4 + i, column=1, value=s["title"])
    link.hyperlink = f"#'{name}'!A1"
    link.font = Font(color="1F5FBF", underline="single")
    index.cell(row=4 + i, column=2, value=s["intro"]).alignment = Alignment(wrap_text=True, vertical="top")

    ws["A1"] = s["title"]
    ws["A1"].font = Font(bold=True, size=14, color="3B2A5C")
    ws["A2"] = s["intro"]
    ws["A2"].alignment = Alignment(wrap_text=True, vertical="top")
    ws.merge_cells(start_row=2, start_column=1, end_row=2, end_column=max(1, len(s["headers"])))
    ws.row_dimensions[2].height = 45
    for c, h in enumerate(s["headers"], 1):
        cell = ws.cell(row=4, column=c, value=h)
        cell.font = Font(bold=True, color="FFFFFF")
        cell.fill = HEAD
        cell.alignment = Alignment(vertical="center")
    for r, row in enumerate(s["rows"], 5):
        for c, v in enumerate(row, 1):
            val = int(v) if v.isdigit() else v
            cell = ws.cell(row=r, column=c, value=val)
            cell.alignment = Alignment(wrap_text=True, vertical="top")
            if r % 2 == 0:
                cell.fill = BAND
    for c, h in enumerate(s["headers"], 1):
        longest = max([len(h)] + [len(row[c - 1]) for row in s["rows"] if c - 1 < len(row)])
        width = min(70 if h in WIDE else 30, max(10, longest + 2))
        ws.column_dimensions[get_column_letter(c)].width = width
    ws.freeze_panes = "A5"
    if s["rows"]:
        ws.auto_filter.ref = f"A4:{get_column_letter(len(s['headers']))}{4 + len(s['rows'])}"

wb.save(out)
print("wrote", out)
