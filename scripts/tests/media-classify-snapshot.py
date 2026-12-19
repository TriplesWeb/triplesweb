"""수동 검증 전용. 저장소 루트에서 python scripts/tests/media-classify-snapshot.py <출력 폴더>.
MEDIA_CLASSIFY_SNAPSHOT에 생성한 snapshot.json 절대 경로를 지정하고 gradlew test --tests '*MediaClassificationDryRunTest' 실행.
"""
import html
import json
import os
from pathlib import Path
import re
import sys
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen


def get(url, headers=None):
    with urlopen(Request(url, headers=headers or {}), timeout=30) as res:
        return res.read().decode()


def snapshot():
    secret = os.getenv("YOUTUBE_API_KEY")
    if not secret:
        secret = next(line.partition("=")[2].strip().strip("\"'") for line in
                      Path(".env").read_text(encoding="utf-8-sig").splitlines()
                      if line.startswith("YOUTUBE_API_KEY="))
    units = 0

    def youtube(resource, **params):
        nonlocal units
        if units >= 200 or resource not in ("channels", "videos", "playlistItems"):
            raise RuntimeError("조회 한도 초과")
        units += 1
        return json.loads(get("https://www.googleapis.com/youtube/v3/" + resource + "?" +
                              urlencode(params), {"X-Goog-Api-Key": secret}))

    def playlist(key, limit):
        ids = []
        token = ""
        while len(ids) < limit:
            page = youtube("playlistItems", part="contentDetails", playlistId=key,
                           pageToken=token, maxResults=min(50, limit - len(ids)))
            ids.extend(item["contentDetails"]["videoId"] for item in page.get("items", []))
            token = page.get("nextPageToken")
            if not token:
                break
        return ids

    site = "https://triples.eht3r.cloud"
    page = get(site + "/media/official")
    choices = json.loads(re.search(r'id="mediaNavChoices">(.*?)</script>', page, re.S)[1])
    tabs = [{"key": key, "label": label.strip(), "subsections": choices.get(key, [])}
            for key, label in re.findall(r'class="site-section-tab[^"]*" href="/media/official\?tab=([^"]+)"[^>]*>([^<]+)</a>',
                                         html.unescape(page)) if key != "all"]
    groups = [{"label": html.unescape(label), "members": members.split(",")}
              for members, label in re.findall(r'data-members="([^"]+)"[^>]*>\s*<span>([^<]+)</span>', page)]
    catalog = json.loads(get(site + "/media/pick-catalog.json?includeShorts=true"))
    rows = {row["youtubeId"]: {k: row.get(k) for k in ("tab", "subsection", "publishedOn")}
            for row in catalog}
    objects = [row["youtubeId"] for row in catalog if row.get("subsectionLabel") == "오브젝트"]
    official = "UCJnL-TBcsYrF2SLs7tmiC8Q"
    channels = {"triplescosmos": official, "MBCkpop": "UCe52oeb7Xv_KaJsEzcKXJJg",
                "KBSKpop": "UCeLPm9yH_a_QH8n6445G-Ow"}
    for handle in ["13년차신인김채연", "Lucky_factory_studio"]:
        channels[handle] = youtube("channels", part="id", forHandle=handle)["items"][0]["id"]
    channels["bMNF7FhxAek"] = youtube("videos", part="snippet", id="bMNF7FhxAek")["items"][0]["snippet"]["channelId"]
    sources = {}
    shorts = []
    for name, channel in channels.items():
        for prefix in ("UUSH", "UULF"):
            try:
                ids = playlist(prefix + channel[2:], 100 if channel == official else 50)
            except HTTPError as error:
                if error.code != 404:
                    raise
                print(name, prefix, "playlist not available")
                ids = []
            sources[name + "-" + prefix] = ids
            if prefix == "UUSH":
                shorts.extend(ids)
    mv = playlist("PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY", 1000)
    sources["MV"] = mv
    ids = list(dict.fromkeys([i for part in sources.values() for i in part] + objects))
    videos = []
    for start in range(0, len(ids), 50):
        batch = youtube("videos", part="snippet,statistics,status,contentDetails", id=",".join(ids[start:start+50]))
        for item in batch.get("items", []):
            info = item["snippet"]
            videos.append(dict(id=item["id"], title=info["title"], description=info.get("description", ""),
                               publishedOn=info["publishedAt"][:10], channelId=info["channelId"],
                               channelTitle=info["channelTitle"], liveBroadcastContent=info["liveBroadcastContent"],
                               isoDuration=item["contentDetails"]["duration"], viewCount=int(item["statistics"].get("viewCount", 0)),
                               publicVideo=item["status"]["privacyStatus"] == "public" and
                               item["status"]["uploadStatus"] == "processed"))
    channel_ids = list({v["channelId"] for v in videos})
    audiences = {}
    for start in range(0, len(channel_ids), 50):
        for item in youtube("channels", part="snippet,statistics", id=",".join(channel_ids[start:start+50]))["items"]:
            stats = item["statistics"]
            audiences[item["id"]] = dict(subscribers=int(stats.get("subscriberCount", 0)),
                                         subscriberCountKnown="subscriberCount" in stats and not stats.get("hiddenSubscriberCount"),
                                         description=item["snippet"].get("description", ""))
    return dict(tabs=tabs, groups=groups, rows=rows, objects=objects, channels=channels, audiences=audiences,
                sources=sources, shorts=shorts, videos=videos, units=units)


if __name__ == "__main__":
    output = Path(sys.argv[1]).resolve()
    output.mkdir(exist_ok=True, parents=True)
    data = snapshot()
    (output / "snapshot.json").write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")
    print(len(data["tabs"]), "tabs,", len(data["videos"]), "videos,", data["units"], "units")
