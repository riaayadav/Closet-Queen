const { chromium } = require("playwright");
(async () => {
  const browser = await chromium.launch({
    executablePath: process.env.CHROMIUM_PATH,
  });
  try {
    const p = await browser.newPage({ viewport: { width: 390, height: 844 } });
    p.setDefaultTimeout(8000);
    p.on("pageerror", (e) => {
      process.exitCode = 1;
      console.error(e);
    });
    p.on("response", (r) => {
      if (r.status() >= 400) {
        process.exitCode = 1;
        console.error("HTTP", r.url());
      }
    });
    const go = async (route) => {
      await p.goto("http://127.0.0.1:8193/" + route);
      await p.waitForTimeout(180);
      if (
        await p.evaluate(
          () =>
            document.body.scrollWidth > innerWidth ||
            document.body.innerText.includes("We couldn’t open"),
        )
      )
        throw Error(route);
    };
    for (let role of ["client", "admin"]) {
      await go("Closet-Queen/");
      if (role === "admin") {
        await p.evaluate(() => sessionStorage.clear());
        await p.reload();
      }
      await p.click('[data-action="demo-' + role + '"]');
      await p.waitForSelector(".stats");
      for (let key of role === "client"
        ? "dashboard closet collection builder outfits favorites planner seasonal laundry feedback profile".split(
            " ",
          )
        : "dashboard users labels rules moderation collection feedback announcements reports profile".split(
            " ",
          )) {
        await go("Closet-Queen/#" + key);
        console.log(
          key,
          await p.locator("h1").first().textContent(),
          await p.evaluate(() => document.body.scrollWidth),
        );
        if (key === "planner") {
          await p.locator("[data-action=add-plan]").first().click();
          await p.click("dialog button[type=submit]");
          await p.waitForSelector("[data-action=delete-plan]");
          await p.reload();
          await p.waitForSelector("[data-action=delete-plan]");
        }
        if (key === "builder") {
          await p.locator('[data-action="select-piece"]').first().click();
          await p.locator('[data-action="select-piece"]').nth(1).click();
          await p.fill("#f-name", "Garden party");
          await p.click("#builder-form button.btn");
          await p.waitForURL("**/#outfits");
          await p.reload();
          await p.getByText("Garden party").first().waitFor();
        }
      }
    }
  } finally {
    await browser.close();
  }
})();
