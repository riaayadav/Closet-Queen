const demoApi = localStudio(
  "queen-v1",
  seed,
  async (db, path, input, user, { check, now, profile }) => {
    const mine = (row) => row.user_id === user.id;
    const find = (rows, id) => rows.find((r) => r.id === Number(id));
    const piece = (id) => find(db.clothing, id);
    const labels = (row) => {
      const result = { ...row };
      for (const key of ["category", "season", "occasion"])
        if (row[key + "_id"])
          result[key] = find(db.labels, row[key + "_id"]).name;
      return result;
    };
    const owned = (r) => ({
      ...labels(r),
      owner: find(db.users, r.user_id)?.name,
    });
    if (path === "state") {
      const clients = db.users.filter((u) => u.role === "CLIENT");
      const totals = (kind) =>
        db.labels
          .filter((l) => l.kind === kind)
          .map((l) => ({
            name: l.name,
            total: db.clothing.filter((c) => c[kind + "_id"] === l.id).length,
          }));
      const growth = {};
      for (const u of clients) {
        const day = u.created_at.slice(0, 10);
        growth[day] = (growth[day] || 0) + 1;
      }
      const view = {
        user,
        settings: db.settings,
        labels: db.labels,
        announcements: db.announcements,
        catalog: db.catalog.map(labels),
        rules: db.rules.map(labels),
        clothing: db.clothing.filter(mine).map(labels),
        outfits: db.outfits
          .filter(mine)
          .map((o) => ({
            ...labels(o),
            items: o.items.map((i) => labels(piece(i))),
          })),
        plans: db.plans
          .filter(mine)
          .map((p) => ({
            ...p,
            outfit_name: find(db.outfits, p.outfit_id).name,
          }))
          .sort((a, b) => a.plan_date.localeCompare(b.plan_date)),
        feedback: db.feedback.filter(mine),
      };
      if (user.role === "ADMIN")
        Object.assign(view, {
          users: db.users.map((u) => ({
            ...profile(u),
            created_at: u.created_at,
          })),
          reports: db.reports.map((r) => ({
            ...owned(r),
            clothing_name: piece(r.clothing_id).name,
            image: piece(r.clothing_id).image,
          })),
          allClothing: db.clothing.map(owned),
          allFeedback: db.feedback.map(owned),
          activity: db.activity,
          categoryStats: totals("category"),
          seasonStats: totals("season"),
          growth: Object.entries(growth).map(([day, total]) => ({
            day,
            total,
          })),
          stats: {
            users: clients.length,
            active_users: clients.filter((u) => u.active).length,
            clothing: db.clothing.length,
            outfits: db.outfits.length,
            pending_feedback: db.feedback.filter((f) => f.status === "Pending")
              .length,
          },
        });
      return { read: view };
    }
    if (path === "upload") {
      const file = input.get("image");
      check(
        ["image/jpeg", "image/png"].includes(file.type),
        "Choose a JPEG or PNG.",
      );
      const bitmap = await createImageBitmap(file);
      const canvas = document.createElement("canvas");
      const scale = Math.min(1, 1200 / Math.max(bitmap.width, bitmap.height));
      canvas.width = bitmap.width * scale;
      canvas.height = bitmap.height * scale;
      canvas
        .getContext("2d")
        .drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      bitmap.close();
      return { read: { image: canvas.toDataURL("image/png") } };
    }
    const data = { ...input },
      id = Number(data.id);
    delete data.id;
    for (const key in data)
      if (key.endsWith("_id")) data[key] = Number(data[key]);
    const [kind, op] = path.replace("admin/", "").split("/");
    const table =
      {
        catalog: "catalog",
        clothing: "clothing",
        content: "clothing",
        feedback: "feedback",
      }[kind] || kind + "s";
    const rows = db[table],
      row = rows && find(rows, id);
    const remove = (key, test) => (db[key] = db[key].filter((r) => !test(r)));
    const used = (o) => o.items.includes(id);
    if (id && !path.startsWith("admin/"))
      check(row && mine(row), "Item unavailable.");
    if (kind === "user") check(row?.role === "CLIENT", "Select a client.");
    if (kind === "label" && op === "delete")
      check(
        !["clothing", "outfits", "catalog", "rules"].some((k) =>
          db[k].some((r) => r[row.kind + "_id"] === id),
        ),
        "This label is in use.",
      );
    if (kind === "outfit" && op === "save") {
      data.items = [...new Set(data.items.split(",").map(Number))];
      check(
        data.items.length >= 2 &&
          data.items.length <= 12 &&
          data.items.every(
            (i) => piece(i) && mine(piece(i)) && !piece(i).laundry,
          ),
        "Choose 2–12 available pieces.",
      );
    }
    if (kind === "plan" && op === "save") {
      const look = find(db.outfits, data.outfit_id);
      check(
        look && mine(look) && look.items.every((i) => !piece(i).laundry),
        "Choose an outfit with no laundry pending.",
      );
      remove("plans", (p) => mine(p) && p.plan_date === data.plan_date);
    }
    if (path === "admin/banner/save")
      db.settings.find((s) => s.setting_key === "banner").setting_value =
        data.banner;
    else if (op === "delete") {
      if (kind === "user")
        for (const key of [
          "clothing",
          "outfits",
          "plans",
          "feedback",
          "reports",
        ])
          remove(key, (r) => r.user_id === id);
      if (kind === "clothing")
        check(
          !db.outfits.some(used),
          "Remove this piece from your saved outfits first.",
        );
      if (table === "clothing") {
        remove("reports", (r) => r.clothing_id === id);
        for (const outfit of db.outfits.filter(used))
          outfit.items = outfit.items.filter((i) => i !== id);
        remove("outfits", (o) => o.items.length < 2);
      }
      remove(table, (r) => r.id === id);
      remove("plans", (p) => !find(db.outfits, p.outfit_id));
    } else if (op === "toggle") row.active = !row.active;
    else if (op === "resolve") row.status = "Resolved";
    else if (["laundry", "favorite"].includes(op)) row[op] = !row[op];
    else if (row) Object.assign(row, data);
    else {
      if (kind === "clothing") data.laundry = false;
      if (kind === "outfit") data.favorite = false;
      if (["feedback", "report"].includes(kind)) data.status = "Pending";
      db[table].unshift({
        ...data,
        id: ++db.next,
        user_id: user.id,
        created_at: now,
      });
    }
    db.activity.unshift({
      description: kind + " · " + op,
      owner: user.name,
      created_at: now,
    });
    db.activity = db.activity.slice(0, 30);
  },
);
