"""Упрощённый клиент Дневник.ру для Windows и Linux: оценки, итоговые оценки по предметам.

Вход: откройте страницу входа, войдите, затем вставьте адрес страницы, на которую вас перекинуло
(в нём есть access_token=...), либо сам токен.
"""
import json
import re
import statistics
import threading
import tkinter as tk
import urllib.error
import urllib.request
import webbrowser
from datetime import date
from tkinter import messagebox, ttk

API = "https://api.dnevnik.ru/v2/"
AUTH = ("https://login.dnevnik.ru/oauth2?response_type=token&client_id=b8006d75-70a9-4291-885c-13d8511bb2ae"
        "&scope=CommonInfo,EducationalInfo,FriendsAndRelatives")


def api(path, token):
    req = urllib.request.Request(API + path, headers={"Access-Token": token, "User-Agent": "dnevnik-desktop"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.load(resp)


def extract_token(text):
    match = re.search(r"access_token=([^&\s#]+)", text)
    return match.group(1) if match else text.strip()


def ident(obj, *names):
    for n in names:
        v = obj.get(n)
        if isinstance(v, dict):
            v = v.get("id") or v.get("id_str")
        if v not in (None, ""):
            return str(v)
    return ""


def load(token):
    ctx = api("users/me/context", token)
    person = str(ctx.get("personId", ""))
    group = (ctx.get("eduGroups") or [{}])[0]
    group_id = str(group.get("id_str") or group.get("id") or "")
    name = " ".join(x for x in (ctx.get("firstName"), ctx.get("lastName")) if x)
    year_start = date.today().replace(month=9, day=1)
    if date.today() < year_start:
        year_start = year_start.replace(year=year_start.year - 1)
    subjects = api(f"edu-groups/{group_id}/subjects", token)
    rows = []
    for subject in subjects:
        sid = str(subject.get("id_str") or subject.get("id"))
        marks = api(f"persons/{person}/subjects/{sid}/marks/{year_start}/{date.today()}", token)
        values = []
        for m in marks if isinstance(marks, list) else marks.get("marks", []):
            try:
                values.append(float(str(m.get("value", "")).replace(",", ".")))
            except ValueError:
                pass
        rows.append((subject.get("name", sid), values))
    return name or "Ученик", group.get("name", ""), rows


class App(tk.Tk):
    def __init__(self):
        super().__init__()
        self.title("Дневник.ру")
        self.geometry("640x520")
        top = ttk.Frame(self, padding=10)
        top.pack(fill="x")
        ttk.Button(top, text="1. Войти в Дневник.ру", command=lambda: webbrowser.open(AUTH)).pack(side="left")
        self.entry = ttk.Entry(top)
        self.entry.pack(side="left", fill="x", expand=True, padx=8)
        ttk.Button(top, text="2. Загрузить", command=self.start).pack(side="left")
        self.title_label = ttk.Label(self, font=("", 14, "bold"), padding=10)
        self.title_label.pack(anchor="w")
        self.tree = ttk.Treeview(self, columns=("avg", "marks"), show="tree headings")
        self.tree.heading("#0", text="Предмет")
        self.tree.heading("avg", text="Средний")
        self.tree.heading("marks", text="Оценки")
        self.tree.column("avg", width=80, anchor="center")
        self.tree.column("marks", width=300)
        self.tree.pack(fill="both", expand=True, padx=10, pady=10)

    def start(self):
        token = extract_token(self.entry.get())
        if not token:
            messagebox.showinfo("Дневник.ру", "Вставьте адрес страницы после входа или токен")
            return
        threading.Thread(target=self.work, args=(token,), daemon=True).start()

    def work(self, token):
        try:
            result = load(token)
            self.after(0, self.show, result)
        except urllib.error.HTTPError as e:
            self.after(0, messagebox.showerror, "Ошибка", f"HTTP {e.code}")
        except Exception as e:  # noqa: BLE001
            self.after(0, messagebox.showerror, "Ошибка", str(e))

    def show(self, result):
        name, group, rows = result
        self.title_label.config(text=f"{name}  {group}")
        self.tree.delete(*self.tree.get_children())
        for subject, values in rows:
            avg = f"{statistics.mean(values):.2f}" if values else "—"
            self.tree.insert("", "end", text=subject, values=(avg, " ".join(f"{v:g}" for v in values)))


if __name__ == "__main__":
    App().mainloop()
