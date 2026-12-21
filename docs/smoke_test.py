"""Developer smoke test; requires Python Playwright and Chromium. No user media."""
from pathlib import Path
from playwright.sync_api import sync_playwright
from PIL import Image, ImageDraw
import tempfile
import json
root=Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory() as td, sync_playwright() as p:
    browser=p.chromium.launch(executable_path="/usr/bin/chromium",args=["--no-sandbox","--use-fake-device-for-media-stream","--use-fake-ui-for-media-stream"])
    context=browser.new_context(viewport={"width":412,"height":860},accept_downloads=True,permissions=["camera","clipboard-read","clipboard-write"])
    page=context.new_page()
    errors=[]
    page.on("pageerror",lambda error:errors.append(str(error)))
    page.goto((root/"index.html").as_uri())
    page.get_by_role("button",name="Demo",exact=True).click()
    page.wait_for_function("document.querySelector('#dots').textContent==='11' && document.querySelector('#tracked').textContent==='11'")
    page.wait_for_timeout(1000)
    print("demo:", {i:page.locator("#"+i).inner_text() for i in ("dots","tracked","groups","fps","latency","retention")})
    assert page.locator("#groups").inner_text()=="1"
    # Focus-area gesture in live demo: select left half, then clear to restore all 11.
    page.get_by_role("button",name="Select target area").click()
    fit=page.locator("#screen").evaluate("""c=>{const r=c.getBoundingClientRect(),s=Math.min(r.width/c.width,r.height/c.height),w=c.width*s,h=c.height*s;return {x:r.left+(r.width-w)/2,y:r.top+(r.height-h)/2,w,h}}""")
    page.mouse.move(fit["x"]+fit["w"]*.02,fit["y"]+fit["h"]*.02)
    page.mouse.down()
    page.mouse.move(fit["x"]+fit["w"]*.48,fit["y"]+fit["h"]*.98,steps=8)
    page.mouse.up()
    page.wait_for_function("document.querySelector('#dots').textContent==='5'")
    page.get_by_role("button",name="Full frame",exact=True).click()
    page.wait_for_function("document.querySelector('#dots').textContent==='11'")
    for selector in ("#bright","#contrast","#min","#max","#spacing"):
        assert page.locator(selector).is_visible()
    page.locator('#advanced summary').click()
    page.get_by_label("Target mode").select_option("flat")
    page.wait_for_function("document.querySelector('#groups').textContent==='0'")
    page.get_by_role("button",name="Reset settings").click()
    page.wait_for_function("document.querySelector('#groups').textContent==='1'")
    page.get_by_role("button",name="Test This Version").click()
    page.wait_for_function("!document.querySelector('#pass').disabled")
    page.get_by_role("button",name="Looks correct / pass").click()
    assert "Rear camera" in page.locator("#stepTitle").inner_text()
    page.get_by_role("button",name="End test").click()
    page.get_by_role("button",name="Stop",exact=True).click()
    assert page.locator("#dots").inner_text()=="0"
    im=Image.new("RGB",(640,480),(110,115,120));d=ImageDraw.Draw(im)
    for x,y in [(110,110),(310,220),(500,365)]:
        d.ellipse([x-15,y-15,x+15,y+15],fill=(10,10,10));d.ellipse([x-9,y-9,x+9,y+9],fill=(230,230,230))
    im.save(Path(td)/"sample.png")
    page.locator("#file").set_input_files(Path(td)/"sample.png")
    page.wait_for_function("document.querySelector('#dots').textContent==='3'")
    assert page.locator("#tracked").inner_text()=="0" # static image isn't temporal tracking
    page.get_by_role("button",name="Reset IDs").click()
    assert page.locator("#dots").inner_text()=="3"
    with page.expect_download() as download:
        page.get_by_role("button",name="Export diagnostics").click()
    report=json.loads(Path(download.value.path()).read_text())
    assert report["version"]=="0.1.4" and report["summary"]["metrics"]["count"]==3
    assert report["guidedTest"]["overall"]=="PARTIAL"
    assert any(e["event"]=="REPORT_GENERATED" for e in report["events"])
    assert all(e["version"]=="0.1.4" and e["session"]==report["session"] for e in report["events"])
    assert all(e["version"]=="0.1.4" for e in report["previousSessions"])
    page.on("dialog", lambda dialog: dialog.accept())
    page.get_by_role("button",name="New diagnostic session").click()
    with page.expect_download() as fresh_download:
        page.get_by_role("button",name="Export diagnostics").click()
    fresh=json.loads(Path(fresh_download.value.path()).read_text())
    assert fresh["session"]!=report["session"] and not fresh["previousSessions"]
    assert fresh["events"][0]["event"]=="DIAGNOSTIC_SESSION_RESET"
    print("photo, settings, reset, guided test and local diagnostic export passed")
    page.get_by_role("button",name="Start camera").click()
    page.wait_for_function("document.querySelector('#status').textContent==='Tracking' && document.querySelector('#res').textContent!=='—'",timeout=15000)
    print("simulated camera permission and stream passed")
    page.get_by_role("button",name="Stop",exact=True).click()
    page.get_by_role("button",name="Demo",exact=True).click()
    page.wait_for_timeout(500)
    page.screenshot(path="/tmp/slot32-mobile.png",full_page=True)
    assert not errors, errors
    print("PASS: browser smoke, no page errors")
    browser.close()
