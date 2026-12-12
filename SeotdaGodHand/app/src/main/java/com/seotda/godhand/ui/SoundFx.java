package com.seotda.godhand.ui;

import android.media.AudioManager;
import android.media.ToneGenerator;

/** 외부 파일 없이 내장 톤으로 내는 간단한 효과음. 오프라인에서도 동작한다. */
public class SoundFx {

    private ToneGenerator tone;
    private final boolean enabled;

    public SoundFx(boolean enabled) {
        this.enabled = enabled;
        if (enabled) {
            try {
                tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 55);
            } catch (RuntimeException e) {
                tone = null;
            }
        }
    }

    private void play(int toneType, int ms) {
        if (!enabled || tone == null) return;
        try {
            tone.startTone(toneType, ms);
        } catch (RuntimeException ignored) {
            // 소리 재생 실패는 게임 진행에 영향을 주지 않는다.
        }
    }

    public void chip() {
        play(ToneGenerator.TONE_DTMF_1, 40);
    }

    public void deal() {
        play(ToneGenerator.TONE_DTMF_5, 30);
    }

    public void flip() {
        play(ToneGenerator.TONE_DTMF_8, 40);
    }

    public void special() {
        play(ToneGenerator.TONE_PROP_ACK, 220);
    }

    public void win() {
        play(ToneGenerator.TONE_PROP_BEEP2, 350);
    }

    public void release() {
        if (tone != null) {
            tone.release();
            tone = null;
        }
    }
}
