import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File
fun main(args: Array<String>) {
 val d=Disposer.newDisposable()
 try {
  val env=KotlinCoreEnvironment.createForProduction(d, CompilerConfiguration(), EnvironmentConfigFiles.JVM_CONFIG_FILES)
  val factory=KtPsiFactory(env.project,false)
  var count=0;var errors=0
  File(args[0]).walkTopDown().filter { it.extension=="kt" || it.extension=="kts" }.forEach { file ->
   count++;val kt=factory.createFile(file.name,file.readText());PsiTreeUtil.findChildrenOfType(kt,PsiErrorElement::class.java).forEach { e -> errors++;println("${file.path}:${kt.text.take(e.textOffset).count{it=='\n'}+1}: ${e.errorDescription}") }
  }
  println("Kotlin PSI: $count files; $errors syntax errors");check(errors==0)
 } finally {Disposer.dispose(d)}
}
