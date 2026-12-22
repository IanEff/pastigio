// Signs in when Grafana shows its login page. One try per page load: five bad ones lock the account
// for about five minutes, so a wrong password leaves the form up until the hourly reload.
(async () => {
  const { url, user, password } =
    JSON.parse(await browser.runtime.sendNativeMessage("wall", {}));
  if (!user) return;
  // content.fetch sends the page's own Origin, which Grafana checks.
  const response = await content.fetch("/login", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ user, password }),
  });
  await browser.runtime.sendNativeMessage("wall", { status: response.status });
  if (response.ok) location.replace(url);
})();
