package com.balochcoder.assistant.platform

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Foreground, turn-based conversation: one recognition request -> one response -> next request.
 * No audio recording, hidden microphone or overlapping recognition and synthesis. */
class VoiceSession(context:Context,private val maxSilenceRetries:Int=1,private val onStopped:((String)->Unit)?=null,private val preferOnDevice:Boolean=true,private val allowTurn:()->Boolean={PhoneTools.unlocked(context)}) {
    enum class Phase { IDLE, LISTENING, THINKING, SPEAKING }
    private val app=context.applicationContext
    private val handler=Handler(Looper.getMainLooper())
    private var recognizer:SpeechRecognizer?=null
    private var tts:TextToSpeech?=null
    private var ttsReady=false
    private var closed=false
    private var generation=0
    private var utteranceSerial=0
    private var speechWatchdog:Runnable?=null
    private var recognitionWatchdog:Runnable?=null
    private var failures=0
    private var callback:((String,(String,Boolean)->Unit)->Unit)?=null
    var active by mutableStateOf(false);private set
    var phase by mutableStateOf(Phase.IDLE);private set
    var transcript by mutableStateOf("");private set
    var detail by mutableStateOf("");private set
    init {
        tts=TextToSpeech(app){code->handler.post{
            if(closed)return@post
            ttsReady=code==TextToSpeech.SUCCESS && ((tts?.setLanguage(Locale.getDefault())?:TextToSpeech.LANG_NOT_SUPPORTED)>=0 || (tts?.setLanguage(Locale.US)?:TextToSpeech.LANG_NOT_SUPPORTED)>=0)
            tts?.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                override fun onStart(id:String?){}
                override fun onDone(id:String?){handler.post{speechFinished(id)}}
                @Deprecated("Deprecated in Java") override fun onError(id:String?){handler.post{speechFinished(id)}}
                override fun onError(id:String?,errorCode:Int){handler.post{speechFinished(id)}}
            })
        }}
    }
    fun start(onCommand:(String,(String,Boolean)->Unit)->Unit){
        if(closed||active)return
        if(!allowTurn()){detail="Voice access is not available.";onStopped?.invoke(detail);return}
        if(!SpeechRecognizer.isRecognitionAvailable(app)&&!onDeviceAvailable()){detail="Speech recognition is not available. Enable your Android speech service.";onStopped?.invoke(detail);return}
        callback=onCommand;active=true;generation++;failures=0;transcript="";detail="Listening…";listen(generation)
    }
    private fun onDeviceAvailable():Boolean = preferOnDevice && Build.VERSION.SDK_INT>=31 &&
        runCatching{SpeechRecognizer.isOnDeviceRecognitionAvailable(app)}.getOrDefault(false)
    private fun newRecognizer():SpeechRecognizer {
        if(onDeviceAvailable()&&Build.VERSION.SDK_INT>=31) {
            runCatching{SpeechRecognizer.createOnDeviceSpeechRecognizer(app)}.getOrNull()?.let{return it}
        }
        return SpeechRecognizer.createSpeechRecognizer(app)
    }
    private fun isCurrent(token:Int)=active&&!closed&&token==generation
    private fun releaseRecognizer(){
        recognitionWatchdog?.let(handler::removeCallbacks);recognitionWatchdog=null
        val existing=recognizer;recognizer=null
        if(existing!=null)runCatching{existing.destroy()}
    }
    private fun listen(token:Int){
        if(!isCurrent(token))return
        if(!allowTurn()){stop("Voice access ended.");return}
        releaseRecognizer();phase=Phase.LISTENING;transcript="";detail="Listening…"
        try {
            val instance=newRecognizer();recognizer=instance
            fun current()=isCurrent(token)&&recognizer===instance&&phase==Phase.LISTENING
            instance.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(params:Bundle?){if(current())detail="Listening…"}
                override fun onBeginningOfSpeech(){if(current())detail="Hearing you…"}
                override fun onRmsChanged(rmsdB:Float){}
                override fun onBufferReceived(buffer:ByteArray?){}
                override fun onEndOfSpeech(){if(current())detail="Recognizing…"}
                override fun onPartialResults(partialResults:Bundle?){if(current())transcript=partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()}
                override fun onEvent(eventType:Int,params:Bundle?){}
                override fun onResults(results:Bundle?){
                    if(!current())return
                    if(!allowTurn()){stop("Voice access ended.");return}
                    val text=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    releaseRecognizer()
                    if(text.isBlank()){retry(token,"I didn't hear that.");return}
                    failures=0;transcript=text;phase=Phase.THINKING;detail="Thinking…"
                    callback?.invoke(text){reply,end->handler.post{
                        if(!isCurrent(token)||phase!=Phase.THINKING)return@post
                        if(end){stop(reply);return@post}
                        speak(reply,token)
                    }}
                }
                override fun onError(error:Int){
                    if(!current())return
                    releaseRecognizer()
                    when(error){
                        SpeechRecognizer.ERROR_NO_MATCH,SpeechRecognizer.ERROR_SPEECH_TIMEOUT,SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> retry(token,"Didn't hear a clear command.")
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stop("Microphone permission is required.")
                        SpeechRecognizer.ERROR_NETWORK,SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> stop("Speech service couldn't connect. Check network or offline speech settings.")
                        else->stop("Speech service stopped (error $error). Tap voice to try again.")
                    }
                }
            })
            val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
            instance.startListening(intent)
            recognitionWatchdog=Runnable{if(current())stop("Voice turn timed out. Tap to resume.")}.also{handler.postDelayed(it,45_000)}
        }catch(_:Exception){stop("Couldn't use speech recognition. Check microphone permission and speech services.")}
    }
    private fun retry(token:Int,message:String){
        if(!isCurrent(token))return
        failures++
        if(failures>maxSilenceRetries){stop("No speech detected. Tap the voice button to resume.");return}
        detail=message;phase=Phase.THINKING
        handler.postDelayed({if(isCurrent(token))listen(token)},650)
    }
    private fun speak(text:String,token:Int){
        if(!isCurrent(token))return
        if(!allowTurn()){stop("Voice access ended.");return}
        if(text.isBlank()){handler.postDelayed({if(isCurrent(token))listen(token)},450);return}
        phase=Phase.SPEAKING;detail="Speaking…"
        val id="voice-$token-${++utteranceSerial}"
        // Keep the full answer in the chat. Limit spoken reply length to avoid long uninterruptible turns.
        val words=text.take(1500)
        if(!ttsReady||tts?.speak(words,TextToSpeech.QUEUE_FLUSH, null,id)!=TextToSpeech.SUCCESS){
            detail="Voice playback unavailable; response is in chat."
            handler.postDelayed({if(isCurrent(token))listen(token)},900);return
        }
        speechWatchdog=Runnable{if(isCurrent(token)&&phase==Phase.SPEAKING){tts?.stop();speechFinished(id)}}.also{handler.postDelayed(it,90_000)}
    }
    private fun speechFinished(id:String?){
        if(!active||closed||phase!=Phase.SPEAKING||id!="voice-$generation-$utteranceSerial")return
        speechWatchdog?.let(handler::removeCallbacks);speechWatchdog=null
        val token=generation;phase=Phase.THINKING
        handler.postDelayed({if(isCurrent(token))listen(token)},450)
    }
    fun stop(message:String="Voice session ended."){
        val wasActive=active
        generation++;active=false;phase=Phase.IDLE;detail=message;callback=null;transcript=""
        speechWatchdog?.let(handler::removeCallbacks);speechWatchdog=null
        releaseRecognizer();tts?.stop();if(wasActive)onStopped?.invoke(message)
    }
    fun close(){stop();closed=true;tts?.shutdown();tts=null}
}
