package br.edu.ifpe.loanhouse.data.remote

import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

/** Resposta do ViaCEP. Quando o CEP não existe, a API devolve só {"erro": true}. */
data class EnderecoViaCep(
    val cep: String? = null,
    val logradouro: String? = null,
    val bairro: String? = null,
    val localidade: String? = null,
    val uf: String? = null,
    val erro: Boolean? = null,
)

/** API REST pública do ViaCEP (https://viacep.com.br). A mesma que o site usa em web/js/services/viacep.js. */
interface ViaCepApi {
    @GET("ws/{cep}/json/")
    fun buscar(@Path("cep") cep: String): Call<EnderecoViaCep>
}

object ViaCep {

    private val api: ViaCepApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://viacep.com.br/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ViaCepApi::class.java)
    }

    /** Só os números do CEP, ou null se não tiver 8 dígitos. */
    fun somenteNumeros(cep: String): String? = cep.filter { it.isDigit() }.takeIf { it.length == 8 }

    /**
     * Busca o endereço. aoReceber recebe null quando o CEP não existe.
     * Os callbacks do Retrofit já chegam na thread principal, então podem mexer na tela.
     * Devolve a chamada para a tela poder cancelar ao ser fechada.
     */
    fun buscar(
        cep: String,
        aoReceber: (EnderecoViaCep?) -> Unit,
        aoFalhar: (Throwable) -> Unit,
    ): Call<EnderecoViaCep>? {
        val numeros = somenteNumeros(cep) ?: run {
            aoReceber(null)
            return null
        }
        return api.buscar(numeros).also { chamada ->
            chamada.enqueue(object : Callback<EnderecoViaCep> {
                override fun onResponse(call: Call<EnderecoViaCep>, response: Response<EnderecoViaCep>) {
                    val corpo = response.body()
                    aoReceber(if (!response.isSuccessful || corpo == null || corpo.erro == true) null else corpo)
                }

                override fun onFailure(call: Call<EnderecoViaCep>, t: Throwable) {
                    if (!call.isCanceled) aoFalhar(t)
                }
            })
        }
    }
}
