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
class VoiceSession(context:Context,private val maxSilenceRetries:Int=1,private val onStopped:((String)->Unit)?=null,private val preferOnDevice:Boolean=true,private val allowTurn:()->Boolean={PhoneTools.unlocked(context)},
    private val recognitionLanguage:String?=null,
    private val chooseTranscript:(List<String>)->String={it.firstOrNull().orEmpty()},
    private val onListeningReady:()->Unit={},
    private val onRecognitionIssue:(String)->Unit={}
) {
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
    private var usingOnDevice=false
    private var forceDefaultRecognizer=false
    private var restartTask:Runnable?=null
    private var callback:((String,(String,Boolean)->Unit)->Unit)?=null
    var active by mutableStateOf(false);private set
    var phase by mutableStateOf(Phase.IDLE);private set
    var transcript by mutableStateOf("");private set
    var detail by mutableStateOf("");private set
    init {
        tts=TextToSpeech(app){code->handler.post{
            if(closed)return@post
            ttsReady=code==TextToSpeech.SUCCESS && ((tts?.setLanguage(recognitionLanguage?.let(Locale::forLanguageTag) ?: Locale.getDefault())?:TextToSpeech.LANG_NOT_SUPPORTED)>=0 || (tts?.setLanguage(Locale.US)?:TextToSpeech.LANG_NOT_SUPPORTED)>=0)
            tts?.setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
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
        callback=onCommand;active=true;generation++;failures=0;forceDefaultRecognizer=false;transcript="";detail="Listening…";listen(generation)
    }
    private fun onDeviceAvailable():Boolean = preferOnDevice && Build.VERSION.SDK_INT>=31 &&
        runCatching{SpeechRecognizer.isOnDeviceRecognitionAvailable(app)}.getOrDefault(false)
    private fun newRecognizer():SpeechRecognizer {
        usingOnDevice=false
        if(!forceDefaultRecognizer&&onDeviceAvailable()&&Build.VERSION.SDK_INT>=31) {
            runCatching{SpeechRecognizer.createOnDeviceSpeechRecognizer(app)}.getOrNull()?.let{usingOnDevice=true;return it}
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
        restartTask=null
        releaseRecognizer();phase=Phase.LISTENING;transcript="";detail="Listening…"
        try {
            val instance=newRecognizer();recognizer=instance
            fun current()=isCurrent(token)&&recognizer===instance&&phase==Phase.LISTENING
            var readyReported=false
            fun reportReady(){
                if(!current()||readyReported)return
                readyReported=true
                onListeningReady()
            }
            instance.setRecognitionListener(object:RecognitionListener{
                override fun onReadyForSpeech(params:Bundle?){if(current()){detail="Listening…";reportReady()}}
                override fun onBeginningOfSpeech(){if(current()){detail="Hearing you…";reportReady()}}
                override fun onRmsChanged(rmsdB:Float){}
                override fun onBufferReceived(buffer:ByteArray?){}
                override fun onEndOfSpeech(){if(current())detail="Recognizing…"}
                override fun onPartialResults(partialResults:Bundle?){if(current())transcript=partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()}
                override fun onEvent(eventType:Int,params:Bundle?){}
                override fun onResults(results:Bundle?){
                    if(!current())return
                    if(!allowTurn()){stop("Voice access ended.");return}
                    val hypotheses=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val text=chooseTranscript(hypotheses).trim()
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
                    // Availability of an on-device engine is not proof that its
                    // language model is installed and functioning. Fall back once
                    // to the configured Android recognizer, with the existing
                    // disclosed possibility that the provider uses the network.
                    if(usingOnDevice && !forceDefaultRecognizer &&
                        error in setOf(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_SERVER,
                            SpeechRecognizer.ERROR_SERVER_DISCONNECTED, SpeechRecognizer.ERROR_CLIENT,
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                            SpeechRecognizer.ERROR_AUDIO) && SpeechRecognizer.isRecognitionAvailable(app)){
                        forceDefaultRecognizer=true
                        retry(token,"Offline speech unavailable. Switching to Android speech provider.")
                        return
                    }
                    when(error){
                        SpeechRecognizer.ERROR_NO_MATCH,SpeechRecognizer.ERROR_SPEECH_TIMEOUT,SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> retry(token,"Didn't hear a clear command.")
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> stop("Microphone permission is required.")
                        SpeechRecognizer.ERROR_NETWORK,SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> stop("Speech service couldn't connect. Check network or offline speech settings.")
                        else->stop("Speech service stopped (error $error). Tap voice to try again.")
                    }
                }
            })
            val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,3)
            recognitionLanguage?.let{intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,it)}
            instance.startListening(intent)
            recognitionWatchdog=Runnable{if(current()){
                releaseRecognizer()
                if(!readyReported&&usingOnDevice&&!forceDefaultRecognizer&&SpeechRecognizer.isRecognitionAvailable(app)){
                    forceDefaultRecognizer=true
                    retry(token,"Offline speech timed out. Switching to Android speech provider.")
                }else retry(token,"Speech recognition timed out. Retrying.")
            }}.also{handler.postDelayed(it,45_000)}
        }catch(_:Exception){
            releaseRecognizer()
            if(usingOnDevice&&!forceDefaultRecognizer&&SpeechRecognizer.isRecognitionAvailable(app)){
                forceDefaultRecognizer=true;retry(token,"Offline speech unavailable. Switching to Android speech provider.")
            }else stop("Couldn't use speech recognition. Check microphone permission and speech services.")
        }
    }
    private fun retry(token:Int,message:String){
        if(!isCurrent(token))return
        failures++
        if(failures>maxSilenceRetries){stop("No speech detected. Tap the voice button to resume.");return}
        detail=message;phase=Phase.THINKING
        onRecognitionIssue(message)
        scheduleListen(token,(650L*failures.coerceAtMost(4)))
    }
    private fun scheduleListen(token:Int,delayMs:Long){
        restartTask?.let(handler::removeCallbacks)
        restartTask=Runnable{restartTask=null;if(isCurrent(token))listen(token)}.also{handler.postDelayed(it,delayMs)}
    }
    private fun speak(text:String,token:Int){
        if(!isCurrent(token))return
        if(!allowTurn()){stop("Voice access ended.");return}
        if(text.isBlank()){scheduleListen(token,450);return}
        phase=Phase.SPEAKING;detail="Speaking…"
        val id="voice-$token-${++utteranceSerial}"
        // Keep the full answer in the chat. Limit spoken reply length to avoid long uninterruptible turns.
        val words=text.take(1500)
        if(!ttsReady||tts?.speak(words,TextToSpeech.QUEUE_FLUSH, null,id)!=TextToSpeech.SUCCESS){
            detail="Voice playback unavailable. Listening will resume."
            onRecognitionIssue(detail)
            phase=Phase.THINKING
            scheduleListen(token,450);return
        }
        // A missing TTS completion must not stall a one-line wake acknowledgement
        // for the old 90-second watchdog. Long chat replies retain a larger budget.
        val timeout=(3_000L+words.length*75L).coerceIn(4_000L,90_000L)
        speechWatchdog=Runnable{if(isCurrent(token)&&phase==Phase.SPEAKING){tts?.stop();speechFinished(id)}}.also{handler.postDelayed(it,timeout)}
    }
    private fun speechFinished(id:String?){
        if(!active||closed||phase!=Phase.SPEAKING||id!="voice-$generation-$utteranceSerial")return
        speechWatchdog?.let(handler::removeCallbacks);speechWatchdog=null
        val token=generation;phase=Phase.THINKING
        scheduleListen(token,450)
    }
    fun stop(message:String="Voice session ended."){
        val wasActive=active
        generation++;active=false;phase=Phase.IDLE;detail=message;callback=null;transcript=""
        speechWatchdog?.let(handler::removeCallbacks);speechWatchdog=null
        restartTask?.let(handler::removeCallbacks);restartTask=null
        releaseRecognizer();tts?.stop();if(wasActive)onStopped?.invoke(message)
    }
    fun close(){stop();closed=true;tts?.shutdown();tts=null}
}
