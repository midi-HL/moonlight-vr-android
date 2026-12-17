package com.limelight.vr

import org.json.JSONArray
import org.json.JSONObject

/** Only the original HTTPS Sunshine origin gets form controls. No native JS interface is installed. */
internal class VrWebForm(url: String) {
    private val origin = JSONObject.quote(url)

    // Tokens belong to the live DOM nodes. Replacing an input during an edit must not
    // transfer the edit to whatever control happens to occupy that position afterwards.
    private val setup = """
        if(location.protocol!=='https:' || location.origin!==new URL($origin).origin) return [];
        var state=document.__moonlightVrForm;
        if(!state) state=document.__moonlightVrForm={ids:new WeakMap(),next:1};
        var modal=document.querySelector('dialog[open],.modal.show,[role=dialog][aria-modal=true]');
        var root=modal&&modal.getClientRects().length?modal:document;
        // Older Android WebViews reject compound selectors inside :not().
        var nodes=root.querySelectorAll('input,textarea,select,button,[role=button]');
        function visible(e){
            return e.getClientRects().length>0 && getComputedStyle(e).visibility==='visible' &&
                !e.closest('[hidden],[inert],[aria-hidden=true]');
        }
        function disabled(e){return e.matches(':disabled,[aria-disabled=true]')||e.readOnly;}
        function kind(e){
            if(e.matches('a[href],input[type=password],input[type=hidden],input[type=file]') ||
                /password|one-time-code/.test(e.autocomplete)) return '';
            if(e.tagName==='BUTTON'||e.getAttribute('role')==='button') return 'button';
            if(e.tagName==='SELECT') return e.multiple?'':'select';
            if(e.tagName==='TEXTAREA') return 'text';
            if(['button','submit','reset'].includes(e.type)) return 'button';
            if(['radio','checkbox'].includes(e.type)) return 'toggle';
            if(['text','number','search','url','tel','email'].includes(e.type)) return 'text';
            return '';
        }
    """.trimIndent()

    val snapshot = """(function(){
        $setup
        var controls=[];
        for(var i=0;i<nodes.length&&controls.length<200;i++) {
            var e=nodes[i],type=kind(e);
            if(!type||!visible(e)) continue;
            if(!state.ids.has(e)) state.ids.set(e,state.next++);
            var name=e.getAttribute('aria-label')||(e.labels&&e.labels.length&&e.labels[0].innerText)||
                (type==='button'&&(e.innerText||e.value))||e.placeholder||e.title||e.name||e.id||'';
            var item={id:state.ids.get(e),type:type,name:name.trim().slice(0,256),enabled:!disabled(e)};
            if(type==='toggle') item.checked=e.checked;
            if(type==='select') item.value=e.selectedIndex<0?'':e.options[e.selectedIndex].text;
            if(type==='text') {
                if(e.value.length>4096) item.enabled=false;
                else item.value=e.value;
            }
            controls.push(item);
        }
        return controls;
    })()"""

    private fun script(id: Int, type: String, change: String) = """(function(){
        $setup
        for(var i=0;i<nodes.length;i++){
            var e=nodes[i];
            if(state.ids.get(e)!==$id) continue;
            if(kind(e)!==${JSONObject.quote(type)}||!visible(e)||disabled(e)) return false;
            $change
            return true;
        }
        return false;
    })()"""

    fun cards(controls: JSONArray, fallback: String, perform: (String) -> Unit): List<VrSceneCard> = buildList {
        for (i in 0 until controls.length()) {
            val control = controls.optJSONObject(i) ?: continue
            val id = control.optInt("id")
            val type = control.optString("type")
            val name = control.optString("name").ifBlank { "$fallback ${i + 1}" }
            val value = control.optString("value")
            val enabled = control.optBoolean("enabled")
            val key = "web-form-$id"
            when (type) {
                "toggle", "button" -> add(VrSceneCard(key, name, enabled = enabled,
                    checked = if (type == "toggle") control.optBoolean("checked") else null) {
                    perform(script(id, type, "e.click();"))
                })
                "text" -> add(VrSceneCard(key, name, status = value, enabled = enabled,
                    input = VrTextInput(value, false) { updated ->
                        perform(script(id, type, """
                            e.value=${JSONObject.quote(updated)};
                            e.dispatchEvent(new Event('input',{bubbles:true}));
                            e.dispatchEvent(new Event('change',{bubbles:true}));
                        """))
                    }))
                "select" -> add(VrSceneCard(key, name, status = value, enabled = enabled,
                    adjust = { step ->
                        val delta = if (step > 0) 1 else -1
                        perform(script(id, type, """
                            for(var n=e.selectedIndex+$delta;n>=0&&n<e.options.length;n+=$delta){
                                if(e.options[n].matches(':disabled,[hidden]')) continue;
                                e.selectedIndex=n;
                                e.dispatchEvent(new Event('input',{bubbles:true}));
                                e.dispatchEvent(new Event('change',{bubbles:true}));
                                break;
                            }
                        """))
                    }))
            }
        }
    }
}
