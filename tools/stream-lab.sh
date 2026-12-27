#!/usr/bin/env bash
# stream-lab.sh make <dir>  - self-made test streams (test pictures and tones) of the kinds web pages use, for StreamLabTest:  KESTREL_STREAMLAB=<dir> ./gradlew :core:test --tests "*StreamLabTest" --rerun-tasks
# stream-lab.sh check <dir> - judges the finished files in <dir>/out with ffprobe and ffmpeg: length, tracks, a clean full decode. Needs ffmpeg with libx264, libx265, libopus. Not run by CI. (VDL1)
set -euo pipefail
cmd="${1:?make or check}"; dir="${2:?folder}"; mkdir -p "$dir"; cd "$dir"
if [ "$cmd" = check ]; then
  for f in out/*; do [ -f "$f" ] || continue
    t=$(ffprobe -v error -show_entries stream=codec_type,codec_name -of csv=p=0 "$f" | sort -u | tr "\n" " "); d=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$f")
    k=$(ffprobe -v error -select_streams v -show_entries packet=flags -of csv=p=0 "$f" | grep -c "^K" || true); e=$(ffmpeg -v error -i "$f" -f null - 2>&1 | head -1)
    echo "$f | ${d}s | $t| $k keyframes | ${e:-decodes cleanly}"
  done; exit 0
fi
S=${S:-40}
V="-f lavfi -i testsrc2=size=640x360:rate=24000/1001"
A="-f lavfi -i sine=frequency=440:sample_rate=48000:beep_factor=4"
VC="-c:v libx264 -preset veryfast -crf 26 -g 96 -bf 2 -pix_fmt yuv420p"
F="ffmpeg -hide_banner -loglevel error -y"
mk(){ mkdir -p $1; }
mk muxed_fmp4; $F $V $A -t $S $VC -c:a aac -b:a 96k -f hls -hls_time 4 -hls_segment_type fmp4 -hls_playlist_type vod -hls_segment_filename muxed_fmp4/s%d.m4s muxed_fmp4/index.m3u8 &
mk muxed_ts; $F $V $A -t $S $VC -c:a aac -b:a 96k -f hls -hls_time 4 -hls_playlist_type vod -hls_segment_filename muxed_ts/s%d.ts muxed_ts/index.m3u8 &
mk sep_fmp4_aac; $F $V $A -t $S -map 0:v -map 1:a $VC -c:a aac -b:a 96k -f hls -hls_time 4 -hls_segment_type fmp4 -hls_playlist_type vod -master_pl_name master.m3u8 -var_stream_map "v:0,agroup:a a:0,agroup:a,default:yes" -hls_segment_filename sep_fmp4_aac/s%v_%d.m4s sep_fmp4_aac/v%v.m3u8 &
wait
mk sep_fmp4_eac3; $F $V $A -t $S -map 0:v -map 1:a $VC -c:a eac3 -b:a 192k -ac 2 -f hls -hls_time 4 -hls_segment_type fmp4 -hls_playlist_type vod -master_pl_name master.m3u8 -var_stream_map "v:0,agroup:a a:0,agroup:a,default:yes" -hls_segment_filename sep_fmp4_eac3/s%v_%d.m4s sep_fmp4_eac3/v%v.m3u8 &
mk sep_ts; $F $V $A -t $S -map 0:v -map 1:a $VC -c:a aac -b:a 96k -f hls -hls_time 4 -hls_playlist_type vod -master_pl_name master.m3u8 -var_stream_map "v:0,agroup:a a:0,agroup:a,default:yes" -hls_segment_filename sep_ts/s%v_%d.ts sep_ts/v%v.m3u8 &
mk dash_aac; $F $V $A -t $S -map 0:v -map 1:a $VC -c:a aac -b:a 96k -f dash -seg_duration 4 -use_template 1 -use_timeline 1 dash_aac/index.mpd &
wait
mk dash_opus; $F $V $A -t $S -map 0:v -map 1:a $VC -c:a libopus -b:a 96k -strict -2 -dash_segment_type mp4 -f dash -seg_duration 4 dash_opus/index.mpd &
mk hevc_fmp4; $F $V $A -t 16 -c:v libx265 -x265-params log-level=error -preset ultrafast -crf 30 -g 96 -tag:v hvc1 -pix_fmt yuv420p -c:a aac -f hls -hls_time 4 -hls_segment_type fmp4 -hls_playlist_type vod -hls_segment_filename hevc_fmp4/s%d.m4s hevc_fmp4/index.m3u8 &
mk ts_eac3dvb; $F $V $A -t 16 $VC -c:a eac3 -b:a 192k -mpegts_flags system_b -f hls -hls_time 4 -hls_playlist_type vod -hls_segment_options mpegts_flags=system_b -hls_segment_filename ts_eac3dvb/s%d.ts ts_eac3dvb/index.m3u8 &
mk ts_opus; $F $V $A -t 16 $VC -c:a libopus -f hls -hls_time 4 -hls_playlist_type vod -hls_segment_filename ts_opus/s%d.ts ts_opus/index.m3u8 &
wait
for d in */; do echo "$d $(ls $d | wc -l) files $(du -sh $d | cut -f1)"; done
